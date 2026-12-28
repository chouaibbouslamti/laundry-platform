package com.laundry.fulfilment.internal.persistence;

import com.laundry.fulfilment.internal.domain.TransportLegState;
import java.util.UUID;

/** A persisted transport leg: identity, owning order, leg type, pure state and version. */
public record TransportLegRecord(
    UUID id, UUID orderId, String legType, TransportLegState state, long version) {}
