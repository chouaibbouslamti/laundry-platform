package com.laundry.booking.internal.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Input needed to insert one quotation version. The row starts in {@code SENT}; {@code validUntil}
 * is copied from the quotation validity hours policy by the caller.
 */
public record NewQuotation(
    UUID requestId,
    int versionNumber,
    String currency,
    BigDecimal subtotal,
    BigDecimal total,
    Instant validUntil) {}
