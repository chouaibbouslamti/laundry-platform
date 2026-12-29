package com.laundry.identity.internal.web;

/** Request DTO for login endpoint. */
public record LoginRequest(String email, String password) {
  public LoginRequest {
    if (email == null || email.isBlank()) {
      throw new IllegalArgumentException("Email is required");
    }
    if (password == null || password.isBlank()) {
      throw new IllegalArgumentException("Password is required");
    }
  }
}
