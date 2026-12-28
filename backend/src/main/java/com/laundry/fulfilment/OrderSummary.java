package com.laundry.fulfilment;

import com.laundry.shared.Money;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * The order facts other modules may read: identity, the two parties, the agreed price and the
 * commission terms snapshotted when the order was created.
 *
 * <p>Internal aggregate details (state, hold, payment status, processing step, version) are
 * deliberately absent; they stay inside the fulfilment module.
 */
public record OrderSummary(
    UUID id,
    UUID customerId,
    UUID providerId,
    Money quotedAmount,
    BigDecimal commissionRate,
    int commissionPolicyVersion) {

  public OrderSummary {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(customerId, "customerId");
    Objects.requireNonNull(providerId, "providerId");
    Objects.requireNonNull(quotedAmount, "quotedAmount");
    Objects.requireNonNull(commissionRate, "commissionRate");
    if (commissionRate.signum() < 0 || commissionRate.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException(
          "commissionRate must be between 0 and 1, got: " + commissionRate);
    }
    if (commissionPolicyVersion <= 0) {
      throw new IllegalArgumentException(
          "commissionPolicyVersion must be > 0, got: " + commissionPolicyVersion);
    }
  }
}
