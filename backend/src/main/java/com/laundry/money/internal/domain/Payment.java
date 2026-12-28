package com.laundry.money.internal.domain;

import com.laundry.shared.Money;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable state of a payment for one order ({@code money_payments}).
 *
 * <p>At launch every payment is cash at handover, created directly in status {@code RECORDED} via
 * {@link #recordedCash}. The constructor still accepts every method and status of the table so
 * later card and online payments can be modelled without changing the row shape. Database check
 * constraints mirror the rules here: positive amount and three-letter currency.
 */
public record Payment(
    UUID orderId,
    PaymentMethod method,
    PaymentStatus status,
    Money amount,
    UUID recordedBy,
    Instant recordedAt,
    String externalRef) {

  public Payment {
    Objects.requireNonNull(orderId, "orderId");
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(amount, "amount");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("Payment amount must be positive, got: " + amount);
    }
    if (status != PaymentStatus.PENDING && recordedAt == null) {
      throw new IllegalArgumentException(
          "A payment in status " + status + " must carry a recordedAt timestamp");
    }
    if (status == PaymentStatus.RECORDED && recordedBy == null) {
      throw new IllegalArgumentException("A recorded payment must name who recorded it");
    }
  }

  /** A cash payment recorded at handover (or later while the order is still open). */
  public static Payment recordedCash(
      UUID orderId, Money amount, UUID recordedBy, Instant recordedAt) {
    Objects.requireNonNull(recordedBy, "recordedBy");
    Objects.requireNonNull(recordedAt, "recordedAt");
    return new Payment(
        orderId, PaymentMethod.CASH, PaymentStatus.RECORDED, amount, recordedBy, recordedAt, null);
  }
}
