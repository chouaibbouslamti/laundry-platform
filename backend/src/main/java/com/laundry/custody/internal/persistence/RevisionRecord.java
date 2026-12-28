package com.laundry.custody.internal.persistence;

import com.laundry.custody.internal.domain.RevisionState;
import java.util.UUID;

/** A persisted inventory revision: identity, owning custody record, number, state and version. */
public record RevisionRecord(
    UUID id, UUID custodyRecordId, int revisionNumber, RevisionState state, long version) {}
