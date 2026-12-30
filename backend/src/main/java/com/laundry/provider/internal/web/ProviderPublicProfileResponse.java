package com.laundry.provider.internal.web;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Public provider profile header with post and Clean-star aggregates. */
public record ProviderPublicProfileResponse(
    UUID id,
    String businessName,
    String description,
    String city,
    String addressLine,
    Double latitude,
    Double longitude,
    boolean verified,
    OffsetDateTime createdAt,
    int postCount,
    int totalStars) {}
