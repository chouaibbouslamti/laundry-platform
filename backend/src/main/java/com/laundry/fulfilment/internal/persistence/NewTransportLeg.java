package com.laundry.fulfilment.internal.persistence;

import java.util.UUID;

/**
 * Input needed to insert a transport leg. The leg starts in {@code PLANNED}. {@code legType} is
 * {@code PICKUP} or {@code DELIVERY}; {@code mode} is one of the modes allowed by the schema.
 */
public record NewTransportLeg(UUID orderId, String legType, String mode) {}
