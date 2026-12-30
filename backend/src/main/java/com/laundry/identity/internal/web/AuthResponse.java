package com.laundry.identity.internal.web;

import java.util.List;
import java.util.UUID;

/** Response DTO for authentication endpoints. */
public record AuthResponse(
    UUID userId,
    String email,
    String phone,
    String displayName,
    List<String> roles,
    String sessionToken) {}
