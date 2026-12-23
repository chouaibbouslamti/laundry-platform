package com.laundry.fulfilment.internal.domain;

/**
 * States of a laundry order, exactly as drawn in the canonical order diagram.
 *
 * <p>An order stores its state, {@link Hold}, {@link PaymentStatus} and processing step in separate
 * fields. A hold is a flag that blocks commands and never becomes a state; payment and step
 * progress advance independently of the state transitions.
 *
 * <p>The vocabulary is defined in {@code docs/state-catalogue.md}.
 */
public enum OrderState {
  /** Quotation accepted, an order exists; waiting for pickup or drop-off. */
  AWAITING_COLLECTION,
  /** Provider has the items and custody is open; intake is being recorded. */
  AWAITING_INTAKE,
  /** An inventory revision is submitted and both parties must confirm it. */
  AWAITING_CONFIRMATION,
  /**
   * Revision locked with a price that differs from the accepted quotation; customer must decide.
   */
  AWAITING_PRICE_APPROVAL,
  /** Revision locked (same price or price approved); processing may begin. */
  AWAITING_PROCESSING,
  /** Processing steps are being carried out and tracked separately in {@code processingStep}. */
  IN_PROCESSING,
  /** Return inspection passed or recorded; items are ready to go back to the customer. */
  READY_FOR_RETURN,
  /** Items handed over; the customer has 48 hours to confirm. */
  DELIVERED_PENDING,
  /** The confirmation timer expired; an admin reviews the order instead of auto-confirming it. */
  DELIVERY_UNCONFIRMED,
  /** Delivery confirmed and paid. Terminal. */
  COMPLETED,
  /**
   * Cancelled after collection; the provider must hand the items back before cancellation closes.
   */
  RETURNING,
  /** Cancelled with no goods left to return. Terminal. */
  CANCELLED
}
