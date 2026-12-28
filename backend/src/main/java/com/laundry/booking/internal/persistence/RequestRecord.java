package com.laundry.booking.internal.persistence;

import com.laundry.booking.internal.domain.RequestState;
import java.time.Instant;
import java.util.UUID;

/** A persisted booking request: the state-machine fields plus identity and optimistic version. */
public record RequestRecord(
    UUID id,
    UUID customerId,
    UUID providerId,
    RequestState state,
    long version,
    Instant createdAt,
    Instant updatedAt) {}
