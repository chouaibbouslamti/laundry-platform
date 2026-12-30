package com.laundry.provider.internal.persistence;

import java.math.BigDecimal;
import java.util.UUID;

/** Minimum active price a provider offers for one service type. */
public record ProviderOfferingSummary(
    UUID providerId,
    String serviceCode,
    String serviceName,
    BigDecimal startingPrice,
    String currency) {}
