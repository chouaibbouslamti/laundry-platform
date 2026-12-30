package com.laundry.provider.internal.persistence;

import java.util.UUID;

/** Ownership lookup for a post: its provider profile id and the owning user id. */
public record PostOwnership(UUID providerId, UUID ownerUserId) {}
