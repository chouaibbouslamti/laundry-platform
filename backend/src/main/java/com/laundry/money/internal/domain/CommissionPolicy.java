package com.laundry.money.internal.domain;

import com.laundry.shared.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * One version of the platform commission rate: a fraction between {@code 0.0000} (0 %) and {@code
 * 1.0000} (100 %), stored with four decimal places like {@code money_commission_policies.rate}.
 *
 * <p>Policies are versioned. An order records the policy version and rate current when it was
 * created; inserting version 2 with a new rate never changes what version-1 orders already agreed
 * to. Version 1 is seeded by migration {@code V007} at {@code 0.1000} (10 %).
 */
public record CommissionPolicy(int version, BigDecimal rate) {

  private static final int SCALE = 4;

  /** The policy seeded by {@code V007}: version 1 at 10 %. */
  public static CommissionPolicy initial() {
    return new CommissionPolicy(1, new BigDecimal("0.1000"));
  }

  public CommissionPolicy {
    if (version <= 0) {
      throw new IllegalArgumentException("Commission policy version must be > 0, got: " + version);
    }
    Objects.requireNonNull(rate, "rate");
    try {
      rate = rate.setScale(SCALE, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException tooPrecise) {
      throw new IllegalArgumentException(
          "Commission rate has at most four decimal places, got: " + rate.toPlainString(),
          tooPrecise);
    }
    if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException(
          "Commission rate must be between 0 and 1, got: " + rate.toPlainString());
    }
  }

  /**
   * Applies this rate to a non-negative base amount. The commission is rounded to cents with {@code
   * HALF_UP} inside {@link Money#times(BigDecimal)}.
   */
  public Money commissionOn(Money baseAmount) {
    Objects.requireNonNull(baseAmount, "baseAmount");
    if (baseAmount.isNegative()) {
      throw new IllegalArgumentException("Commission base must not be negative: " + baseAmount);
    }
    return baseAmount.times(rate);
  }
}
