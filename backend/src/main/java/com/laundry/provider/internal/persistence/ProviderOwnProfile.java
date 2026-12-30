package com.laundry.provider.internal.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** The signed-in provider's own profile (includes private-ish fields like phone and status). */
public record ProviderOwnProfile(
    UUID id,
    String businessName,
    String description,
    String phone,
    String city,
    String addressLine,
    Double latitude,
    Double longitude,
    String status,
    boolean listable,
    OffsetDateTime createdAt) {

  public boolean verified() {
    return "VERIFIED".equals(status);
  }
}
