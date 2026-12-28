package com.laundry.booking.internal.persistence;

import java.util.UUID;

/**
 * Input needed to insert a new laundry request. The row starts in {@code SUBMITTED} with currency
 * {@code MAD} and version {@code 0}; PostgreSQL fills the id, timestamps and defaults.
 */
public record NewRequest(UUID customerId, UUID providerId, String transportMode) {}
