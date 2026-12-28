package com.laundry.provider.internal.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ProviderProfileRecord(
    UUID id,
    UUID userId,
    String businessName,
    String legalName,
    String description,
    String phone,
    String city,
    String addressLine,
    Object location, // geography type, stored as object
    String status,
    boolean isListable,
    Integer maxDailyOrders,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    long version) {}
