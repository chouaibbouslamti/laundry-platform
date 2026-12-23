package com.laundry.fulfilment.internal.domain;

/**
 * Payment status of an order, stored separately from the order state.
 *
 * <p>At launch customers pay cash at handover. Recording the cash moves an order from {@link
 * #UNPAID} to {@link #PAID} without changing its state. A cash disagreement leaves the order unpaid
 * and opens a dispute, which places a hold.
 */
public enum PaymentStatus {
  /** No cash recorded yet. */
  UNPAID,
  /** Cash has been recorded; only orders in this status may be completed. */
  PAID
}
