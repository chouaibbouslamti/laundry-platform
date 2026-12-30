package com.laundry.identity.internal.web;

/** Request DTO for registration endpoint. */
public record RegisterRequest(
    String email,
    String password,
    String phone,
    String displayName,
    String role,
    String businessName,
    Double latitude,
    Double longitude,
    AddressDto address) {

  public record AddressDto(
      String label,
      String line1,
      String line2,
      String district,
      String city,
      String postalCode,
      String countryCode) {}

  public RegisterRequest {
    if (email == null || email.isBlank()) {
      throw new IllegalArgumentException("Email is required");
    }
    if (password == null || password.isBlank()) {
      throw new IllegalArgumentException("Password is required");
    }
    if (displayName == null || displayName.isBlank()) {
      throw new IllegalArgumentException("Display name is required");
    }
    if (role == null || role.isBlank()) {
      throw new IllegalArgumentException("Role is required");
    }
    if (address == null) {
      throw new IllegalArgumentException("Address is required");
    }
    if (address.line1() == null || address.line1().isBlank()) {
      throw new IllegalArgumentException("Address line1 is required");
    }
    if (address.city() == null || address.city().isBlank()) {
      throw new IllegalArgumentException("Address city is required");
    }
  }
}
