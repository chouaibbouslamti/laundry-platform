package com.laundry.provider.internal.persistence;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ProviderOfferingRecord(
    UUID id,
    UUID providerId,
    UUID garmentCategoryId,
    UUID serviceTypeId,
    String unit,
    BigDecimal basePrice,
    String currency,
    boolean active,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    long version) {

  public ProviderOfferingRecord active(boolean active) {
    return new ProviderOfferingRecord(
        id,
        providerId,
        garmentCategoryId,
        serviceTypeId,
        unit,
        basePrice,
        currency,
        active,
        createdAt,
        updatedAt,
        version);
  }
}
