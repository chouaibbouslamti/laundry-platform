package com.laundry.fulfilment;

import java.util.UUID;

/**
 * Public contract of the fulfilment module for other modules.
 *
 * <p>Other modules never touch {@code fulfilment_orders} or the internal repositories; they call
 * this interface, which returns only {@link OrderSummary} and applies commands through the same
 * pure order state machine as the rest of the module. The first consumer is {@code money}: when
 * cash is recorded it reads the agreed price and snapshotted commission terms, then asks fulfilment
 * to mark the order paid.
 */
public interface FulfilmentApi {

  /**
   * Returns the public summary of an order.
   *
   * @throws java.util.NoSuchElementException if no order has this id
   */
  OrderSummary requireOrder(UUID orderId);

  /**
   * Applies the {@code RECORD_CASH_PAYMENT} command to the order (locks the row, checks the pure
   * state machine, saves with the optimistic version check) and returns the updated summary.
   *
   * @throws java.util.NoSuchElementException if no order has this id
   * @throws com.laundry.shared.IllegalTransitionException if the order is on hold, already paid or
   *     not in a state where cash can be recorded
   */
  OrderSummary recordCashPayment(UUID orderId);
}
