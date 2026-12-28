package com.laundry.booking.internal.app;

import com.laundry.booking.internal.domain.QuotationCommand;
import com.laundry.booking.internal.domain.QuotationState;
import com.laundry.booking.internal.domain.QuotationStateMachine;
import com.laundry.booking.internal.domain.RequestCommand;
import com.laundry.booking.internal.domain.RequestState;
import com.laundry.booking.internal.domain.RequestStateMachine;
import com.laundry.booking.internal.persistence.NewQuotation;
import com.laundry.booking.internal.persistence.NewRequest;
import com.laundry.booking.internal.persistence.QuotationRecord;
import com.laundry.booking.internal.persistence.QuotationRepository;
import com.laundry.booking.internal.persistence.RequestRecord;
import com.laundry.booking.internal.persistence.RequestRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for the booking lifecycle.
 *
 * <p>This is where transactions live: a transition locks the row ({@code SELECT ... FOR UPDATE}),
 * asks the pure state machine for the next state (which throws {@code IllegalTransitionException}
 * when the command is not allowed), and saves the row. The pure machine stays free of Spring.
 */
@Service
public class BookingService {

  private final RequestRepository requests;
  private final QuotationRepository quotations;

  public BookingService(RequestRepository requests, QuotationRepository quotations) {
    this.requests = requests;
    this.quotations = quotations;
  }

  @Transactional
  public RequestRecord createRequest(NewRequest newRequest) {
    return requests.create(newRequest);
  }

  @Transactional
  public RequestRecord transitionRequest(UUID requestId, RequestCommand command) {
    RequestRecord current = requests.findByIdForUpdate(requestId).orElseThrow();
    RequestState next = RequestStateMachine.transition(current.state(), command);
    return requests.updateState(requestId, next, current.version());
  }

  @Transactional(readOnly = true)
  public RequestRecord getRequest(UUID requestId) {
    return requests.findById(requestId).orElseThrow();
  }

  @Transactional
  public QuotationRecord createQuotation(NewQuotation newQuotation) {
    return quotations.create(newQuotation);
  }

  @Transactional
  public QuotationRecord transitionQuotation(UUID quotationId, QuotationCommand command) {
    QuotationRecord current = quotations.findByIdForUpdate(quotationId).orElseThrow();
    QuotationState next = QuotationStateMachine.transition(current.state(), command);
    return quotations.updateState(quotationId, next, current.version());
  }

  @Transactional(readOnly = true)
  public QuotationRecord getQuotation(UUID quotationId) {
    return quotations.findById(quotationId).orElseThrow();
  }

  /**
   * Submits a new quotation version for a request.
   *
   * <p>Creates a new quotation version in {@code SENT} state tied to the request. The partial
   * unique index {@code booking_quotations_one_sent_per_request} enforces that at most one
   * quotation per request is in {@code SENT} state; supersede the previous version first when
   * issuing a revision.
   */
  @Transactional
  public QuotationRecord submitQuotation(
      UUID requestId,
      int versionNumber,
      String currency,
      BigDecimal subtotal,
      BigDecimal total,
      Instant validUntil) {
    return createQuotation(
        new NewQuotation(requestId, versionNumber, currency, subtotal, total, validUntil));
  }
}
