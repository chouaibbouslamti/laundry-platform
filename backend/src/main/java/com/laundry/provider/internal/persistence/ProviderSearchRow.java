package com.laundry.provider.internal.persistence;

import java.util.UUID;

/** One listable provider row with optional coordinates and distance from the client. */
public record ProviderSearchRow(
    UUID id,
    String businessName,
    String description,
    String city,
    String addressLine,
    Double latitude,
    Double longitude,
    Double distanceKm) {}
