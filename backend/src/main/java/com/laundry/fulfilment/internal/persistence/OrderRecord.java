package com.laundry.fulfilment.internal.persistence;

import com.laundry.fulfilment.internal.domain.LaundryOrder;
import java.util.UUID;

/**
 * A persisted order: identity, the pure {@link LaundryOrder} aggregate (state, hold, payment
 * status, processing step) and the optimistic-lock version.
 */
public record OrderRecord(UUID id, LaundryOrder order, long version) {}
