package com.laundry.fulfilment.internal.domain;

/**
 * A hold is a flag on an order, never a state.
 *
 * <p>While a hold is active every progress command is rejected, the order keeps its current state,
 * payment status and processing step, and lifting the hold resumes exactly where the order stopped.
 * Only one hold can be active at a time.
 */
public enum Hold {
  /** No hold: progress commands are allowed. */
  NONE,
  /** A dispute is open; progress is frozen until the dispute is resolved. */
  DISPUTE,
  /** An administrator suspended progress; resumes when the suspension is lifted. */
  ADMIN
}
