package com.laundry.provider.internal.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** One provider post joined with its provider card fields and engagement counters. */
public record ProviderPostRow(
    UUID id,
    UUID providerId,
    String providerBusinessName,
    String providerCity,
    String providerAddressLine,
    boolean providerVerified,
    String title,
    String bio,
    String locationLabel,
    boolean pickup,
    int starCount,
    int commentCount,
    boolean starredByMe,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt) {}
