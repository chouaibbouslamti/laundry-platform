package com.laundry.provider.internal.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Public card payload for a listable provider returned by discovery search. */
public record ProviderSummary(
    UUID id,
    String businessName,
    String description,
    String city,
    String addressLine,
    Double latitude,
    Double longitude,
    Double distanceKm,
    List<ProviderServiceSummary> services,
    BigDecimal startingPrice,
    String currency) {}
