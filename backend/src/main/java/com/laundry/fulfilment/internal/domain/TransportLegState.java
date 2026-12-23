package com.laundry.fulfilment.internal.domain;

/**
 * States of one transport leg (pickup or delivery).
 *
 * <p>A leg has its own state machine, independent from the order machine: a leg failure does not
 * silently move the order. The canonical vocabulary is defined in {@code docs/state-catalogue.md}.
 */
public enum TransportLegState {
  /** Leg exists (created with the order) but is not scheduled yet. */
  PLANNED,
  /** A slot and assignee are booked. */
  SCHEDULED,
  /** The assignee is travelling to the pickup or delivery point. */
  EN_ROUTE,
  /** The assignee reached the point. */
  ARRIVED,
  /** The leg completed successfully. Terminal. */
  DONE,
  /** The leg failed (for example a no-show or an incident on the road). Terminal. */
  FAILED,
  /** The leg was cancelled before departure. Terminal. */
  CANCELLED
}
