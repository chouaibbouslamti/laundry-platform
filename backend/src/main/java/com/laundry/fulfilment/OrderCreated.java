package com.laundry.fulfilment;

import java.util.Objects;
import java.util.UUID;

/**
 * Domain event published when a new order has been inserted.
 *
 * <p>It is published inside the same transaction as the insert, so synchronous listeners (the
 * commission snapshot in {@code money}) run in that transaction and commit or roll back together
 * with the order. This is a plain Spring application event in Step 5; Step 6 adds the durable
 * Modulith event publication registry on top.
 */
public record OrderCreated(UUID orderId) {

  public OrderCreated {
    Objects.requireNonNull(orderId, "orderId");
  }
}
