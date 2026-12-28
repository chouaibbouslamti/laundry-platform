package com.laundry.money;

import com.laundry.shared.Money;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Result of recording a cash payment: the payment row, the commission snapshot agreed for the order
 * and the ledger posting that books the commission receivable (absent when the commission is zero,
 * because journal lines must be positive).
 */
public record PaymentReceipt(
    UUID paymentId,
    UUID orderId,
    Money amount,
    Instant recordedAt,
    CommissionSnapshot commission,
    Optional<UUID> ledgerPostingId) {

  public PaymentReceipt {
    Objects.requireNonNull(paymentId, "paymentId");
    Objects.requireNonNull(orderId, "orderId");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(recordedAt, "recordedAt");
    Objects.requireNonNull(commission, "commission");
    Objects.requireNonNull(ledgerPostingId, "ledgerPostingId");
    if (!commission.orderId().equals(orderId)) {
      throw new IllegalArgumentException(
          "Commission belongs to order " + commission.orderId() + ", not " + orderId);
    }
    if (!commission.baseAmount().equals(amount)) {
      throw new IllegalArgumentException(
          "Payment amount " + amount + " differs from commission base " + commission.baseAmount());
    }
    if (commission.commissionAmount().isPositive() != ledgerPostingId.isPresent()) {
      throw new IllegalArgumentException(
          "A positive commission needs a ledger posting and a zero commission must not have one");
    }
  }
}
