package com.laundry.provider.internal.persistence;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** A provider's quote on a client request. */
public record ClientRequestQuoteRow(
    UUID id,
    UUID requestId,
    UUID providerUserId,
    String providerBusinessName,
    String providerCity,
    boolean providerVerified,
    BigDecimal quotedPrice,
    String quotedCurrency,
    BigDecimal deliveryPrice,
    String deliveryCurrency,
    String note,
    String status,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt) {}
