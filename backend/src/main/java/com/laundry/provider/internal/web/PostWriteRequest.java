package com.laundry.provider.internal.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** JSON part of the multipart create/update post request. */
public record PostWriteRequest(
    String title,
    String bio,
    String locationLabel,
    Boolean pickup,
    List<PostServiceRequest> services,
    List<UUID> keepImageIds) {

  public record PostServiceRequest(
      String serviceCode, String label, BigDecimal price, String currency, String unit) {}
}
