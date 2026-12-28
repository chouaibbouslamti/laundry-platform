package com.laundry.money.internal.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.PostgresTestSupport;
import com.laundry.fulfilment.internal.app.OrderService;
import com.laundry.fulfilment.internal.domain.Hold;
import com.laundry.fulfilment.internal.domain.OrderCommand;
import com.laundry.fulfilment.internal.domain.OrderState;
import com.laundry.fulfilment.internal.persistence.NewOrder;
import com.laundry.fulfilment.internal.persistence.OrderRecord;
import com.laundry.money.CommissionSnapshot;
import com.laundry.money.MoneyApi;
import com.laundry.money.PaymentReceipt;
import com.laundry.money.PostingReceipt;
import com.laundry.money.PostingRequest;
import com.laundry.money.PostingRequest.Side;
import com.laundry.money.internal.domain.CommissionPolicy;
import com.laundry.money.internal.domain.EntryDirection;
import com.laundry.money.internal.domain.LedgerEntry;
import com.laundry.money.internal.domain.PaymentMethod;
import com.laundry.money.internal.domain.PaymentStatus;
import com.laundry.money.internal.persistence.CommissionRepository;
import com.laundry.money.internal.persistence.LedgerRepository;
import com.laundry.money.internal.persistence.PaymentRecord;
import com.laundry.money.internal.persistence.PaymentRepository;
import com.laundry.shared.CurrencyCode;
import com.laundry.shared.IllegalTransitionException;
import com.laundry.shared.Money;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * End-to-end tests for Step 5 against PostgreSQL 18 + PostGIS: commission snapshots, cash payment
 * recording, the double-entry ledger, the database guards and concurrency.
 *
 * <p>Every test creates its own random ids; the shared container is not reset between tests.
 */
@SpringBootTest
class MoneyIntegrationTest extends PostgresTestSupport {

  private static final List<OrderCommand> TO_READY_FOR_RETURN =
      List.of(
          OrderCommand.COLLECT,
          OrderCommand.SUBMIT_INVENTORY_REVISION,
          OrderCommand.LOCK_INVENTORY_SAME_PRICE,
          OrderCommand.START_PROCESSING,
          OrderCommand.PASS_RETURN_INSPECTION);

  @Autowired private MoneyApi money;
  @Autowired private OrderService orders;
  @Autowired private CommissionRepository commissions;
  @Autowired private PaymentRepository payments;
  @Autowired private LedgerRepository ledger;
  @Autowired private JdbcClient jdbc;

  @Test
  void orderCreationSnapshotsTheCommissionPolicy() {
    OrderRecord created = createOrder("150.00", 1, "0.1000");

    CommissionSnapshot snapshot = money.commissionFor(created.id());
    assertThat(snapshot.orderId()).isEqualTo(created.id());
    assertThat(snapshot.policyVersion()).isEqualTo(1);
    assertThat(snapshot.rate()).isEqualByComparingTo("0.1000");
    assertThat(snapshot.baseAmount()).isEqualTo(Money.of("150.00", CurrencyCode.MAD));
    assertThat(snapshot.commissionAmount()).isEqualTo(Money.of("15.00", CurrencyCode.MAD));
    assertThat(
            count(
                "SELECT count(*) FROM money_order_commission_snapshots WHERE order_id = :id",
                created.id()))
        .isEqualTo(1L);
    assertThat(count("SELECT count(*) FROM money_payments WHERE order_id = :id", created.id()))
        .isZero();

    assertThatThrownBy(() -> money.commissionFor(UUID.randomUUID()))
        .isInstanceOf(NoSuchElementException.class);
  }

  @Test
  void cashPaymentDebitsReceivableCreditsRevenueAndMarksTheOrderPaid() {
    UUID orderId = createPayableOrder("150.00", 1, "0.1000");
    UUID recordedBy = UUID.randomUUID();

    PaymentReceipt receipt = money.recordCash(orderId, recordedBy);

    assertThat(receipt.orderId()).isEqualTo(orderId);
    assertThat(receipt.amount()).isEqualTo(Money.of("150.00", CurrencyCode.MAD));
    assertThat(receipt.recordedAt()).isNotNull();
    assertThat(receipt.commission().policyVersion()).isEqualTo(1);
    assertThat(receipt.commission().rate()).isEqualByComparingTo("0.1000");
    assertThat(receipt.commission().baseAmount()).isEqualTo(Money.of("150.00", CurrencyCode.MAD));
    assertThat(receipt.commission().commissionAmount())
        .isEqualTo(Money.of("15.00", CurrencyCode.MAD));
    assertThat(receipt.ledgerPostingId()).isPresent();

    OrderRecord order = orders.getOrder(orderId);
    assertThat(order.order().state()).isEqualTo(OrderState.READY_FOR_RETURN);
    assertThat(order.order().paymentStatus())
        .isEqualTo(com.laundry.fulfilment.internal.domain.PaymentStatus.PAID);

    PaymentRecord payment = payments.findByOrderId(orderId).orElseThrow();
    assertThat(payment.id()).isEqualTo(receipt.paymentId());
    assertThat(payment.payment().orderId()).isEqualTo(orderId);
    assertThat(payment.payment().method()).isEqualTo(PaymentMethod.CASH);
    assertThat(payment.payment().status()).isEqualTo(PaymentStatus.RECORDED);
    assertThat(payment.payment().amount()).isEqualTo(Money.of("150.00", CurrencyCode.MAD));
    assertThat(payment.payment().recordedBy()).isEqualTo(recordedBy);
    assertThat(payment.payment().recordedAt()).isEqualTo(receipt.recordedAt());
    assertThat(payment.version()).isZero();

    List<LedgerEntry> entries = ledger.findByOrderId(orderId);
    assertThat(entries).hasSize(2);
    UUID postingId = receipt.ledgerPostingId().orElseThrow();
    assertThat(entries)
        .allSatisfy(entry -> {
          assertThat(entry.postingId()).isEqualTo(postingId);
          assertThat(entry.orderId()).isEqualTo(orderId);
          assertThat(entry.amount()).isEqualTo(Money.of("15.00", CurrencyCode.MAD));
          assertThat(entry.description()).isNotBlank();
        });
    assertThat(entries)
        .extracting(entry -> entry.accountCode() + ":" + entry.direction())
        .containsExactlyInAnyOrder("provider_receivable:DEBIT", "platform_revenue:CREDIT");

    // Cash-first: the provider keeps the cash, so no provider earning is credited.
    assertThat(count("SELECT count(*) FROM money_earnings WHERE order_id = :id", orderId)).isZero();
    assertThat(money.reconciliationMismatches()).isEmpty();
  }

  @Test
  void recordingCashTwiceLeavesOnePaymentAndOnePosting() {
    UUID orderId = createPayableOrder("150.00", 1, "0.1000");
    UUID recordedBy = UUID.randomUUID();
    money.recordCash(orderId, recordedBy);

    assertThatThrownBy(() -> money.recordCash(orderId, recordedBy))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("already recorded");

    assertThat(count("SELECT count(*) FROM money_payments WHERE order_id = :id", orderId))
        .isEqualTo(1L);
    assertThat(count("SELECT count(*) FROM money_ledger_entries WHERE order_id = :id", orderId))
        .isEqualTo(2L);
    assertThat(
            count(
                "SELECT count(DISTINCT posting_id) FROM money_ledger_entries WHERE order_id = :id",
                orderId))
        .isEqualTo(1L);
  }

  @Test
  void cashCannotBeRecordedBeforeTheOrderIsPayableOrWhileOnHold() {
    OrderRecord created = createOrder("100.00", 1, "0.1000");
    UUID recordedBy = UUID.randomUUID();

    assertThatThrownBy(() -> money.recordCash(created.id(), recordedBy))
        .isInstanceOf(IllegalTransitionException.class);

    driveToReady(created.id());
    orders.placeHold(created.id(), Hold.DISPUTE);
    assertThatThrownBy(() -> money.recordCash(created.id(), recordedBy))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("hold");

    assertThat(count("SELECT count(*) FROM money_payments WHERE order_id = :id", created.id()))
        .isZero();
    assertThat(
            count("SELECT count(*) FROM money_ledger_entries WHERE order_id = :id", created.id()))
        .isZero();
    assertThat(orders.getOrder(created.id()).order().paymentStatus())
        .isEqualTo(com.laundry.fulfilment.internal.domain.PaymentStatus.UNPAID);
    // The snapshot exists from order creation and is untouched by the rejected attempts.
    assertThat(money.commissionFor(created.id()).commissionAmount())
        .isEqualTo(Money.of("10.00", CurrencyCode.MAD));
  }

  @Test
  void concurrentCashRecordingsCreateExactlyOnePaymentAndOnePosting() throws Exception {
    UUID orderId = createPayableOrder("150.00", 1, "0.1000");
    CyclicBarrier startTogether = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    List<Future<PaymentReceipt>> futures = new ArrayList<>();
    try {
      for (int i = 0; i < 2; i++) {
        UUID actor = UUID.randomUUID();
        futures.add(
            pool.submit(() -> {
              startTogether.await();
              return money.recordCash(orderId, actor);
            }));
      }
      int accepted = 0;
      int rejected = 0;
      for (Future<PaymentReceipt> future : futures) {
        try {
          PaymentReceipt receipt = future.get();
          assertThat(receipt.orderId()).isEqualTo(orderId);
          accepted++;
        } catch (ExecutionException conflict) {
          assertThat(conflict.getCause()).isInstanceOf(IllegalTransitionException.class);
          rejected++;
        }
      }
      assertThat(accepted).isEqualTo(1);
      assertThat(rejected).isEqualTo(1);
    } finally {
      pool.shutdownNow();
    }

    assertThat(count("SELECT count(*) FROM money_payments WHERE order_id = :id", orderId))
        .isEqualTo(1L);
    assertThat(count("SELECT count(*) FROM money_ledger_entries WHERE order_id = :id", orderId))
        .isEqualTo(2L);
    assertThat(orders.getOrder(orderId).order().paymentStatus())
        .isEqualTo(com.laundry.fulfilment.internal.domain.PaymentStatus.PAID);
    assertThat(money.reconciliationMismatches()).isEmpty();
  }

  @Test
  void newPolicyVersionDoesNotChangeExistingSnapshotAndSnapshotsAreImmutable() throws SQLException {
    OrderRecord first = createOrder("150.00", 1, "0.1000");
    int nextVersion = commissions.findCurrentPolicy().orElseThrow().policy().version() + 1;
    CommissionPolicy nextPolicy = new CommissionPolicy(nextVersion, new BigDecimal("0.1500"));
    assertThat(commissions.insertPolicy(nextPolicy)).isNotNull();
    OrderRecord second = createOrder("200.00", nextVersion, "0.1500");

    CommissionSnapshot firstSnapshot = money.commissionFor(first.id());
    CommissionSnapshot secondSnapshot = money.commissionFor(second.id());
    assertThat(firstSnapshot.policyVersion()).isEqualTo(1);
    assertThat(firstSnapshot.rate()).isEqualByComparingTo("0.1000");
    assertThat(firstSnapshot.commissionAmount()).isEqualTo(Money.of("15.00", CurrencyCode.MAD));
    assertThat(secondSnapshot.policyVersion()).isEqualTo(nextVersion);
    assertThat(secondSnapshot.rate()).isEqualByComparingTo("0.1500");
    assertThat(secondSnapshot.commissionAmount()).isEqualTo(Money.of("30.00", CurrencyCode.MAD));

    assertSqlStateOnStatement(
        "UPDATE money_order_commission_snapshots SET commission_amount = 99.00"
            + " WHERE order_id = ?",
        "23514",
        first.id());
    assertSqlStateOnStatement(
        "DELETE FROM money_order_commission_snapshots WHERE order_id = ?", "23514", second.id());
    assertThat(money.commissionFor(first.id())).isEqualTo(firstSnapshot);

    driveToReady(first.id());
    driveToReady(second.id());
    PaymentReceipt firstReceipt = money.recordCash(first.id(), UUID.randomUUID());
    PaymentReceipt secondReceipt = money.recordCash(second.id(), UUID.randomUUID());
    assertThat(firstReceipt.commission().commissionAmount())
        .isEqualTo(Money.of("15.00", CurrencyCode.MAD));
    assertThat(secondReceipt.commission().commissionAmount())
        .isEqualTo(Money.of("30.00", CurrencyCode.MAD));
    assertThat(ledger.findByOrderId(first.id()))
        .allSatisfy(
            entry -> assertThat(entry.amount()).isEqualTo(Money.of("15.00", CurrencyCode.MAD)));
    assertThat(ledger.findByOrderId(second.id()))
        .allSatisfy(
            entry -> assertThat(entry.amount()).isEqualTo(Money.of("30.00", CurrencyCode.MAD)));
  }

  @Test
  void zeroCommissionRecordsThePaymentWithoutALedgerPosting() {
    int nextVersion = commissions.findCurrentPolicy().orElseThrow().policy().version() + 1;
    assertThat(
            commissions.insertPolicy(new CommissionPolicy(nextVersion, new BigDecimal("0.0000"))))
        .isNotNull();
    UUID orderId = createPayableOrder("50.00", nextVersion, "0.0000");

    PaymentReceipt receipt = money.recordCash(orderId, UUID.randomUUID());

    assertThat(receipt.commission().rate()).isEqualByComparingTo("0.0000");
    assertThat(receipt.commission().commissionAmount())
        .isEqualTo(Money.of("0.00", CurrencyCode.MAD));
    assertThat(receipt.ledgerPostingId()).isEmpty();
    assertThat(count("SELECT count(*) FROM money_payments WHERE order_id = :id", orderId))
        .isEqualTo(1L);
    assertThat(count("SELECT count(*) FROM money_ledger_entries WHERE order_id = :id", orderId))
        .isZero();
    assertThat(orders.getOrder(orderId).order().paymentStatus())
        .isEqualTo(com.laundry.fulfilment.internal.domain.PaymentStatus.PAID);
    assertThat(money.reconciliationMismatches()).isEmpty();
  }

  @Test
  void databaseRejectsUnbalancedAndMixedCurrencyPostingsAtCommit() throws SQLException {
    UUID receivable =
        jdbc.sql("SELECT id FROM money_ledger_accounts WHERE code = 'provider_receivable'")
            .query(UUID.class)
            .single();
    UUID revenue =
        jdbc.sql("SELECT id FROM money_ledger_accounts WHERE code = 'platform_revenue'")
            .query(UUID.class)
            .single();

    // One line alone never balances (credit total is 0.00).
    assertCommitRejected(List.of(new RawLine(receivable, "DEBIT", "10.00", "MAD")));
    // Two lines with the wrong amount.
    assertCommitRejected(
        List.of(
            new RawLine(receivable, "DEBIT", "10.00", "MAD"),
            new RawLine(revenue, "CREDIT", "9.99", "MAD")));
    // Two lines with the same number but different currencies.
    assertCommitRejected(
        List.of(
            new RawLine(receivable, "DEBIT", "10.00", "MAD"),
            new RawLine(revenue, "CREDIT", "10.00", "EUR")));

    // A balanced posting commits and is then visible through the repository.
    UUID postingId = UUID.randomUUID();
    try (Connection connection = open()) {
      connection.setAutoCommit(false);
      insertRawLine(connection, postingId, receivable, "DEBIT", "10.00", "MAD");
      insertRawLine(connection, postingId, revenue, "CREDIT", "10.00", "MAD");
      connection.commit();
    }
    assertThat(ledger.findByPostingId(postingId)).hasSize(2);
  }

  @Test
  void publicPostingApiPostsMultiLineEntriesAndRejectsInvalidRequests() {
    UUID orderId = UUID.randomUUID();
    PostingReceipt receipt =
        money.post(
            new PostingRequest(
                orderId,
                "Manual accrual",
                List.of(
                    line("provider_receivable", Side.DEBIT, "7.00"),
                    line("provider_receivable", Side.DEBIT, "3.00"),
                    line("platform_revenue", Side.CREDIT, "10.00"))));

    assertThat(receipt.debitTotal()).isEqualTo(Money.of("10.00", CurrencyCode.MAD));
    assertThat(receipt.creditTotal()).isEqualTo(Money.of("10.00", CurrencyCode.MAD));
    List<LedgerEntry> entries = ledger.findByPostingId(receipt.postingId());
    assertThat(entries).hasSize(3);
    assertThat(entries)
        .allSatisfy(entry -> {
          assertThat(entry.orderId()).isEqualTo(orderId);
          assertThat(entry.description()).isEqualTo("Manual accrual");
        });
    assertThat(
            entries.stream()
                .filter(entry -> entry.direction() == EntryDirection.DEBIT)
                .map(LedgerEntry::amount)
                .toList())
        .containsExactlyInAnyOrder(
            Money.of("7.00", CurrencyCode.MAD), Money.of("3.00", CurrencyCode.MAD));
    assertThat(
            entries.stream()
                .filter(entry -> entry.direction() == EntryDirection.CREDIT)
                .map(LedgerEntry::amount)
                .toList())
        .containsExactly(Money.of("10.00", CurrencyCode.MAD));
    assertThat(money.reconciliationMismatches()).isEmpty();

    assertThatThrownBy(() ->
            money.post(
                new PostingRequest(
                    UUID.randomUUID(),
                    "Unbalanced",
                    List.of(
                        line("provider_receivable", Side.DEBIT, "10.00"),
                        line("platform_revenue", Side.CREDIT, "9.99")))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("unbalanced");

    UUID rejectedOrderId = UUID.randomUUID();
    assertThatThrownBy(() ->
            money.post(
                new PostingRequest(
                    rejectedOrderId,
                    "Unknown account",
                    List.of(
                        line("provider_receivable", Side.DEBIT, "5.00"),
                        line("no_such_account", Side.CREDIT, "5.00")))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Unknown ledger account");
    assertThat(
            count(
                "SELECT count(*) FROM money_ledger_entries WHERE order_id = :id", rejectedOrderId))
        .isZero();
  }

  private OrderRecord createOrder(String amount, int policyVersion, String rate) {
    return orders.createOrder(
        new NewOrder(
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            "MAD",
            new BigDecimal(amount),
            new BigDecimal(rate),
            policyVersion));
  }

  private UUID createPayableOrder(String amount, int policyVersion, String rate) {
    OrderRecord created = createOrder(amount, policyVersion, rate);
    driveToReady(created.id());
    return created.id();
  }

  private void driveToReady(UUID orderId) {
    for (OrderCommand command : TO_READY_FOR_RETURN) {
      orders.apply(orderId, command);
    }
  }

  private long count(String sql, UUID orderId) {
    return jdbc.sql(sql).param("id", orderId).query(Long.class).single();
  }

  private static PostingRequest.Line line(String accountCode, Side side, String amount) {
    return new PostingRequest.Line(accountCode, side, Money.of(amount, CurrencyCode.MAD));
  }

  private static Connection open() throws SQLException {
    return DriverManager.getConnection(
        postgres().getJdbcUrl(), postgres().getUsername(), postgres().getPassword());
  }

  private static void assertCommitRejected(List<RawLine> lines) throws SQLException {
    try (Connection connection = open()) {
      connection.setAutoCommit(false);
      try {
        UUID postingId = UUID.randomUUID();
        for (RawLine line : lines) {
          insertRawLine(
              connection,
              postingId,
              line.accountId(),
              line.direction(),
              line.amount(),
              line.currency());
        }
        assertThatThrownBy(connection::commit)
            .isInstanceOf(SQLException.class)
            .satisfies(
                error -> assertThat(((SQLException) error).getSQLState()).isEqualTo("23514"));
      } finally {
        connection.rollback();
      }
    }
  }

  private static void insertRawLine(
      Connection connection,
      UUID postingId,
      UUID accountId,
      String direction,
      String amount,
      String currency)
      throws SQLException {
    try (PreparedStatement statement =
        connection.prepareStatement(
            "INSERT INTO money_ledger_entries"
                + " (posting_id, account_id, direction, amount, currency)"
                + " VALUES (?, ?, ?, ?, ?)")) {
      statement.setObject(1, postingId);
      statement.setObject(2, accountId);
      statement.setString(3, direction);
      statement.setBigDecimal(4, new BigDecimal(amount));
      statement.setString(5, currency);
      statement.executeUpdate();
    }
  }

  private static void assertSqlStateOnStatement(String sql, String expectedState, UUID orderId)
      throws SQLException {
    try (Connection connection = open();
        PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setObject(1, orderId);
      assertThatThrownBy(statement::executeUpdate)
          .isInstanceOf(SQLException.class)
          .satisfies(
              error -> assertThat(((SQLException) error).getSQLState()).isEqualTo(expectedState));
    }
  }

  private record RawLine(UUID accountId, String direction, String amount, String currency) {}
}
