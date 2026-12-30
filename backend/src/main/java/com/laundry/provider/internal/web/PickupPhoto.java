package com.laundry.provider.internal.web;

import java.time.OffsetDateTime;

/** Single photo in a pickup record. */
public record PickupPhoto(
    String url, int itemNumber, OffsetDateTime timestamp, String description) {

  public PickupPhoto {
    // timestamp and description can be null
  }
}
