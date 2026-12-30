package com.laundry.identity.internal.web;

import java.util.List;
import java.util.UUID;

/** Response DTO for the current-user endpoint. */
public record UserResponse(
    UUID userId, String email, String phone, String displayName, List<String> roles) {}
