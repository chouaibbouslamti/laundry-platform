package com.laundry.provider.internal.persistence;

import java.util.UUID;

/** Who wrote a comment and who owns the post it belongs to (for delete authorization). */
public record PostCommentOwnership(UUID authorUserId, UUID postOwnerUserId) {}
