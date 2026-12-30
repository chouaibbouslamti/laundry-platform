package com.laundry.provider.internal.web;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Pickup record as rendered in API responses. */
public record OrderPickupResponse(
    UUID id,
    UUID orderId,
    UUID providerId,
    String providerBusinessName,
    String providerCity,
    UUID clientId,
    String clientName,
    int actualCount,
    String unit,
    List<PickupPhoto> photos,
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
    List<PickupPhoto> damagePhotos,
    String damageNotes,
    String damageLiability,
    OffsetDateTime createdAt) {}
