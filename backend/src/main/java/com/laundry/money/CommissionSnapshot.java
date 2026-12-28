package com.laundry.money;

import com.laundry.shared.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;

/**
 * The commission terms agreed for one order, copied when the order was created and never edited
 * afterwards.
 *
 * <p>It records the policy version and rate that were in force, the base amount the commission was
 * computed on and the resulting commission amount. The constructor recomputes the commission from
 * the base and rate and rejects a mismatch, so a snapshot read from the database or built in memory
 * can never hold inconsistent numbers. The commission is rounded to cents with {@link
 * RoundingMode#HALF_UP}, the same rule as {@link Money#times(BigDecimal)}.
 */
public record CommissionSnapshot(
    UUID orderId, int policyVersion, BigDecimal rate, Money baseAmount, Money commissionAmount) {

  private static final int RATE_SCALE = 4;

  public CommissionSnapshot {
    Objects.requireNonNull(orderId, "orderId");
    if (policyVersion <= 0) {
      throw new IllegalArgumentException(
          "Commission policy version must be > 0, got: " + policyVersion);
    }
    Objects.requireNonNull(rate, "rate");
    try {
      rate = rate.setScale(RATE_SCALE, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException tooPrecise) {
      throw new IllegalArgumentException(
          "Commission rate has at most four decimal places, got: " + rate.toPlainString(),
          tooPrecise);
    }
    if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException(
          "Commission rate must be between 0 and 1, got: " + rate.toPlainString());
    }
    Objects.requireNonNull(baseAmount, "baseAmount");
    Objects.requireNonNull(commissionAmount, "commissionAmount");
    if (baseAmount.isNegative()) {
      throw new IllegalArgumentException("Commission base must not be negative: " + baseAmount);
    }
    Money expected = baseAmount.times(rate);
    if (!commissionAmount.equals(expected)) {
      throw new IllegalArgumentException(
          "Commission "
              + commissionAmount
              + " does not match "
              + rate.toPlainString()
              + " of "
              + baseAmount
              + " (expected "
              + expected
              + ")");
    }
  }
}
