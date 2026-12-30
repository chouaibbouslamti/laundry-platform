package com.laundry.provider.internal.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Public provider profile shown on the feed/profile page (no phone or verification workflow). */
public record ProviderPublicProfile(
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
