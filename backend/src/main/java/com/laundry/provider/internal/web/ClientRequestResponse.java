package com.laundry.provider.internal.web;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Client request as rendered for providers (list) or client (detail). */
public record ClientRequestResponse(
    UUID id,
    String serviceCode,
    int itemCount,
    String unit,
    BigDecimal budgetPrice,
    String budgetCurrency,
    String pickupLocation,
    Double pickupLatitude,
    Double pickupLongitude,
    OffsetDateTime readyBy,
    String status,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    Double distanceKm,
    int quoteCount,
    List<ProviderQuoteResponse> quotes) {

  public record ProviderQuoteResponse(
      UUID id,
      UUID providerId,
      String providerBusinessName,
      String providerCity,
      boolean providerVerified,
      BigDecimal quotedPrice,
      String quotedCurrency,
      BigDecimal deliveryPrice,
      String deliveryCurrency,
      String note,
      String status,
      OffsetDateTime createdAt) {}

  public record AcceptQuoteResponse(ClientRequestResponse request) {}
}
