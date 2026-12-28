package com.laundry.custody.internal.persistence;

import java.util.UUID;

/**
 * Input needed to open custody when items are collected. {@code orderId} is an opaque id owned by
 * {@code fulfilment}; the record opens at collection with a bag seal and a declared piece count.
 */
public record NewCustodyRecord(
    UUID orderId, String bagSeal, int declaredPieces, int clauseVersion) {}
