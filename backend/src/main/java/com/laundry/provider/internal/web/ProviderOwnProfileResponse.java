package com.laundry.provider.internal.web;

import java.time.OffsetDateTime;
import java.util.UUID;

/** The signed-in provider's own profile shown on the provider dashboard. */
public record ProviderOwnProfileResponse(
    UUID id,
    String businessName,
    String description,
    String phone,
    String city,
    String addressLine,
    Double latitude,
    Double longitude,
    String status,
    boolean isListable,
    boolean verified,
    OffsetDateTime createdAt) {}
