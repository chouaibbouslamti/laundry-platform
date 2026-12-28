package com.laundry.money.internal.app;

import com.laundry.fulfilment.FulfilmentApi;
import com.laundry.fulfilment.OrderSummary;
import com.laundry.money.CommissionSnapshot;
import com.laundry.money.PaymentReceipt;
import com.laundry.money.internal.persistence.PaymentRecord;
import com.laundry.money.internal.persistence.PaymentRepository;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records cash received by the provider at handover.
 *
 * <p>The whole flow is one transaction:
 *
 * <ol>
 *   <li>{@code fulfilment} locks the order row, applies {@code RECORD_CASH_PAYMENT} through the
 *       pure order state machine and moves payment status from {@code UNPAID} to {@code PAID};
 *   <li>the order's commission snapshot is loaded (normally written when the order was created);
 *   <li>the payment row is inserted once per order;
 *   <li>the commission is posted as DEBIT {@code provider_receivable} / CREDIT {@code
 *       platform_revenue}. A zero commission posts nothing because journal lines must be positive.
 * </ol>
 *
 * <p>The provider keeps the customer's cash minus the commission; no provider earning is credited
 * because the platform never holds that money. If any step fails, everything rolls back.
 */
@Service
public class RecordCashPayment {

  private final FulfilmentApi fulfilment;
  private final ApplyCommission commissions;
  private final PaymentRepository payments;
  private final PostLedgerEntry ledger;
  private final Clock clock;

  public RecordCashPayment(
      FulfilmentApi fulfilment,
      ApplyCommission commissions,
      PaymentRepository payments,
      PostLedgerEntry ledger,
      Clock clock) {
    this.fulfilment = fulfilment;
    this.commissions = commissions;
    this.payments = payments;
    this.ledger = ledger;
    this.clock = clock;
  }

  @Transactional
  public PaymentReceipt recordCash(UUID orderId, UUID recordedBy) {
    Objects.requireNonNull(orderId, "orderId");
    Objects.requireNonNull(recordedBy, "recordedBy");
    OrderSummary paidOrder = fulfilment.recordCashPayment(orderId);
    CommissionSnapshot commission = commissions.ensureSnapshot(paidOrder);
    PaymentRecord payment =
        payments.insertCash(paidOrder.id(), paidOrder.quotedAmount(), recordedBy, clock.instant());
    Optional<UUID> ledgerPostingId =
        commission.commissionAmount().isPositive()
            ? Optional.of(ledger.postCommission(paidOrder.id(), commission.commissionAmount()))
            : Optional.empty();
    return new PaymentReceipt(
        payment.id(),
        paidOrder.id(),
        payment.payment().amount(),
        payment.payment().recordedAt(),
        commission,
        ledgerPostingId);
  }
}
