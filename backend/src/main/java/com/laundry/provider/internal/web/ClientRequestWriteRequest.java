package com.laundry.provider.internal.web;

import java.math.BigDecimal;

/** Client request creation payload. */
public record ClientRequestWriteRequest(
    String serviceCode,
    int itemCount,
    String unit,
    BigDecimal budgetPrice,
    String budgetCurrency,
    String pickupLocation,
    Double pickupLatitude,
    Double pickupLongitude,
    String readyBy) {

  public ClientRequestWriteRequest {
    if (serviceCode == null || serviceCode.isBlank()) {
      throw new IllegalArgumentException("Service type is required");
    }
    if (itemCount <= 0) {
      throw new IllegalArgumentException("Item count must be positive");
    }
    if (unit == null || unit.isBlank()) {
      throw new IllegalArgumentException("Unit is required");
    }
    if (budgetPrice == null || budgetPrice.signum() < 0) {
      throw new IllegalArgumentException("Budget price must be zero or positive");
    }
    if (pickupLocation == null || pickupLocation.trim().isEmpty()) {
      throw new IllegalArgumentException("Pickup location is required");
    }
  }
}
