package com.laundry.provider.internal.web;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** A provider post as rendered in the public feed, provider profile and provider dashboard. */
public record ProviderPostResponse(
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
    List<ServiceItem> services,
    List<ImageItem> images,
    int starCount,
    int commentCount,
    boolean starredByMe,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt) {

  public record ServiceItem(
      String serviceCode, String label, BigDecimal price, String currency, String unit) {}

  public record ImageItem(UUID id, String url, String contentType, int byteSize) {}
}
