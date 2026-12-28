package com.laundry.booking.internal.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.PostgresTestSupport;
import com.laundry.booking.internal.domain.QuotationCommand;
import com.laundry.booking.internal.domain.QuotationState;
import com.laundry.booking.internal.domain.RequestCommand;
import com.laundry.booking.internal.domain.RequestState;
import com.laundry.booking.internal.persistence.NewQuotation;
import com.laundry.booking.internal.persistence.NewRequest;
import com.laundry.booking.internal.persistence.QuotationRecord;
import com.laundry.booking.internal.persistence.RequestRecord;
import com.laundry.booking.internal.persistence.RequestRepository;
import com.laundry.shared.ConcurrentUpdateException;
import com.laundry.shared.IllegalTransitionException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Persistence tests for booking requests and versioned quotations: the pure state machines stay in
 * charge, the partial unique index keeps at most one {@code SENT} quotation per request, and the
 * optimistic {@code version} column rejects stale writes.
 */
@SpringBootTest
class BookingIntegrationTest extends PostgresTestSupport {

  @Autowired private BookingService booking;
  @Autowired private RequestRepository requests;
  @Autowired private JdbcClient jdbc;

  private static NewQuotation quotation(UUID requestId, int versionNumber, String total) {
    return new NewQuotation(
        requestId,
        versionNumber,
        "MAD",
        new BigDecimal(total),
        new BigDecimal(total),
        Instant.now().plus(Duration.ofHours(24)));
  }

  @Test
  void requestLifecycleIsPersistedAndIllegalCommandsChangeNothing() {
    RequestRecord created =
        booking.createRequest(
            new NewRequest(UUID.randomUUID(), UUID.randomUUID(), "PICKUP_AND_DELIVERY"));

    assertThat(created.id()).isNotNull();
    assertThat(created.state()).isEqualTo(RequestState.SUBMITTED);
    assertThat(created.version()).isZero();
    assertThat(created.createdAt()).isNotNull();
    assertThat(created.updatedAt()).isNotNull();

    RequestRecord accepted = booking.transitionRequest(created.id(), RequestCommand.ACCEPT_REQUEST);
    assertThat(accepted.state()).isEqualTo(RequestState.ACCEPTED);
    assertThat(accepted.version()).isEqualTo(1);

    assertThatThrownBy(
            () -> booking.transitionRequest(created.id(), RequestCommand.DECLINE_REQUEST))
        .isInstanceOf(IllegalTransitionException.class);

    RequestRecord unchanged = booking.getRequest(created.id());
    assertThat(unchanged.state()).isEqualTo(RequestState.ACCEPTED);
    assertThat(unchanged.version()).isEqualTo(1);
  }

  @Test
  void staleOptimisticWriteIsRejected() {
    RequestRecord created =
        booking.createRequest(new NewRequest(UUID.randomUUID(), UUID.randomUUID(), "PICKUP"));
    booking.transitionRequest(created.id(), RequestCommand.ACCEPT_REQUEST);

    assertThatThrownBy(() -> requests.updateState(created.id(), RequestState.CANCELLED, 0L))
        .isInstanceOf(ConcurrentUpdateException.class);

    assertThat(booking.getRequest(created.id()).state()).isEqualTo(RequestState.ACCEPTED);
  }

  @Test
  void atMostOneQuotationPerRequestMayBeSent() {
    UUID requestId =
        booking
            .createRequest(new NewRequest(UUID.randomUUID(), UUID.randomUUID(), "DROP_OFF"))
            .id();

    QuotationRecord first = booking.createQuotation(quotation(requestId, 1, "120.00"));
    assertThat(first.state()).isEqualTo(QuotationState.SENT);

    assertThatThrownBy(() -> booking.createQuotation(quotation(requestId, 2, "110.00")))
        .isInstanceOf(DataIntegrityViolationException.class);

    QuotationRecord superseded =
        booking.transitionQuotation(first.id(), QuotationCommand.SUPERSEDE);
    assertThat(superseded.state()).isEqualTo(QuotationState.SUPERSEDED);

    QuotationRecord second = booking.createQuotation(quotation(requestId, 2, "110.00"));
    assertThat(second.state()).isEqualTo(QuotationState.SENT);

    int sentCount =
        jdbc.sql(
                "SELECT count(*)::int FROM booking_quotations"
                    + " WHERE request_id = :requestId AND state = 'SENT'")
            .param("requestId", requestId)
            .query(Integer.class)
            .single();
    assertThat(sentCount).isEqualTo(1);

    QuotationRecord accepted = booking.transitionQuotation(second.id(), QuotationCommand.ACCEPT);
    assertThat(accepted.state()).isEqualTo(QuotationState.ACCEPTED);
    OffsetDateTime acceptedAt =
        jdbc.sql("SELECT accepted_at FROM booking_quotations WHERE id = :id")
            .param("id", second.id())
            .query(OffsetDateTime.class)
            .single();
    assertThat(acceptedAt).isNotNull();
  }

  @Test
  void concurrentAcceptRequestLetsExactlyOneWin() throws Exception {
    UUID requestId =
        booking.createRequest(new NewRequest(UUID.randomUUID(), UUID.randomUUID(), "PICKUP")).id();

    CyclicBarrier startTogether = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<RequestRecord>> futures = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
        futures.add(
            pool.submit(() -> {
              startTogether.await();
              return booking.transitionRequest(requestId, RequestCommand.ACCEPT_REQUEST);
            }));
      }

      int successes = 0;
      int illegalTransitions = 0;
      for (Future<RequestRecord> future : futures) {
        try {
          RequestRecord result = future.get();
          assertThat(result.state()).isEqualTo(RequestState.ACCEPTED);
          successes++;
        } catch (java.util.concurrent.ExecutionException failure) {
          assertThat(failure.getCause()).isInstanceOf(IllegalTransitionException.class);
          illegalTransitions++;
        }
      }

      assertThat(successes).isEqualTo(1);
      assertThat(illegalTransitions).isEqualTo(1);
    } finally {
      pool.shutdownNow();
    }

    RequestRecord finalState = booking.getRequest(requestId);
    assertThat(finalState.state()).isEqualTo(RequestState.ACCEPTED);
    assertThat(finalState.version()).isEqualTo(1);
  }
}
