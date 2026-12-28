package com.laundry.booking.internal.persistence;

import com.laundry.booking.internal.domain.QuotationState;
import java.util.UUID;

/** A persisted quotation version: identity, owning request, version number and state. */
public record QuotationRecord(
    UUID id, UUID requestId, int versionNumber, QuotationState state, long version) {}
