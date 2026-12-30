package com.laundry.provider.internal.web;

import java.time.OffsetDateTime;
import java.util.UUID;

/** One comment on a provider post; {@code canDelete} is computed for the current viewer. */
public record PostCommentResponse(
    UUID id,
    UUID postId,
    UUID authorUserId,
    String authorName,
    String authorRole,
    String body,
    OffsetDateTime createdAt,
    boolean canDelete) {}
