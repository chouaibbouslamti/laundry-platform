package com.laundry.provider.internal.web;

import java.util.List;

/** Provider submits pickup record with count and photos. */
public record ProviderPickupSubmitRequest(
    int actualCount,
    String unit,
    List<PickupPhoto> photos,
    String providerNotes,
    boolean damageReported,
    List<PickupPhoto> damagePhotos,
    String damageNotes) {

  public ProviderPickupSubmitRequest {
    if (actualCount < 0) {
      throw new IllegalArgumentException("Actual count cannot be negative");
    }
    if (unit == null || unit.isBlank()) {
      throw new IllegalArgumentException("Unit is required");
    }
    if (photos == null || photos.isEmpty()) {
      throw new IllegalArgumentException("At least one photo is required");
    }
    if (photos.size() > 20) {
      throw new IllegalArgumentException("Maximum 20 photos allowed");
    }
    if (damageReported && (damagePhotos == null || damagePhotos.isEmpty())) {
      throw new IllegalArgumentException("Damage photos required when damage is reported");
    }
  }
}
