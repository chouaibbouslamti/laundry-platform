package com.laundry.provider.internal.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Pickup record with photo evidence and mutual confirmation state. */
public record OrderPickupRow(
    UUID id,
    UUID orderId,
    UUID providerUserId,
    UUID clientUserId,
    int actualCount,
    String unit,
    String photosJson,
    String providerNotes,
    OffsetDateTime providerSubmittedAt,
    boolean clientConfirmed,
    Integer clientCount,
    String clientNotes,
    OffsetDateTime clientRespondedAt,
    Integer finalCount,
    String status,
    OffsetDateTime lockedAt,
    boolean damageReported,
    String damagePhotosJson,
    String damageNotes,
    String damageLiability,
    OffsetDateTime createdAt) {}
