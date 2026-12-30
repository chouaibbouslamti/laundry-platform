package com.laundry.provider.internal.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** One comment on a provider post. Author name and role are snapshotted at write time. */
public record ProviderPostCommentRecord(
    UUID id,
    UUID postId,
    UUID authorUserId,
    String authorName,
    String authorRole,
    String body,
    OffsetDateTime createdAt) {}
