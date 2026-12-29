package com.laundry.identity.internal.persistence;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record UserRecord(
    UUID id,
    String phone,
    String email,
    String displayName,
    boolean isActive,
    long version,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    String tokenHash,
    String passwordHash,
    List<String> roles) {}
