package com.laundry.provider.internal.persistence;

import java.util.UUID;

/** Metadata for a post photo; the binary data is fetched separately by id. */
public record ProviderPostImageMeta(
    UUID id, UUID postId, String contentType, int byteSize, int sortOrder) {}
