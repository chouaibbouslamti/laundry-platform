package com.laundry.fulfilment.internal.persistence;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Input needed to insert an order when a quotation is accepted.
 *
 * <p>{@code requestId}, {@code quotationId}, {@code customerId} and {@code providerId} are opaque
 * ids owned by other modules; the row starts in {@code AWAITING_COLLECTION}, unpaid, no hold, step
 * {@code 0}. The commission rate and policy version are copied (snapshotted) from the commission
 * policy that was current when the order was created; later policy versions never change them.
 */
public record NewOrder(
    UUID requestId,
    UUID quotationId,
    UUID customerId,
    UUID providerId,
    String currency,
    BigDecimal quotedAmount,
    BigDecimal commissionRate,
    int commissionPolicyVersion) {}
