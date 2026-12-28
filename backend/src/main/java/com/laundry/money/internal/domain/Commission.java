package com.laundry.money.internal.domain;

import com.laundry.shared.Money;
import java.util.Objects;

/**
 * The commission a policy charges on a base amount: base, rate/version and the resulting commission
 * all together.
 *
 * <p>The compact constructor recomputes the commission from the policy and rejects a mismatch, so a
 * snapshot read from the database or built in memory can never carry inconsistent numbers.
 */
public record Commission(CommissionPolicy policy, Money baseAmount, Money commissionAmount) {

  public Commission {
    Objects.requireNonNull(policy, "policy");
    Objects.requireNonNull(baseAmount, "baseAmount");
    Objects.requireNonNull(commissionAmount, "commissionAmount");
    if (baseAmount.isNegative()) {
      throw new IllegalArgumentException("Commission base must not be negative: " + baseAmount);
    }
    Money expected = policy.commissionOn(baseAmount);
    if (!commissionAmount.equals(expected)) {
      throw new IllegalArgumentException(
          "Commission "
              + commissionAmount
              + " does not match "
              + policy.rate()
              + " of "
              + baseAmount
              + " (expected "
              + expected
              + ")");
    }
  }

  /** Computes the commission for {@code baseAmount} under {@code policy}. */
  public static Commission of(CommissionPolicy policy, Money baseAmount) {
    Objects.requireNonNull(policy, "policy");
    Objects.requireNonNull(baseAmount, "baseAmount");
    return new Commission(policy, baseAmount, policy.commissionOn(baseAmount));
  }
}
