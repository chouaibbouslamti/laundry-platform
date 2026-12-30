package com.laundry.identity;

import java.util.UUID;

/**
 * Published after a new account is created and its role assigned. Other modules listen to provision
 * their own records (for example, the provider module creates a DRAFT profile).
 */
public record UserRegistered(
    UUID userId,
    String role,
    String displayName,
    String phone,
    String businessName,
    String city,
    String addressLine,
    Double latitude,
    Double longitude) {}
