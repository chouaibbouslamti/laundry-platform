package com.laundry.provider.internal.persistence;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** A client laundry request as seen by providers (with distance and engagement). */
public record ClientRequestRow(
    UUID id,
    UUID clientUserId,
    String serviceCode,
    int itemCount,
    String unit,
    BigDecimal budgetPrice,
    String budgetCurrency,
    String pickupLocation,
    Double pickupLatitude,
    Double pickupLongitude,
    OffsetDateTime readyBy,
    String status,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    Double distanceKm,
    int quoteCount,
    boolean quotedByMe) {}
