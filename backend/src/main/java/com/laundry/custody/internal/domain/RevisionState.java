package com.laundry.custody.internal.domain;

/**
 * States of one inventory revision while the two parties confirm it.
 *
 * <p>A revision is immutable once {@link #LOCKED}: the second confirmation locks it in the same
 * transaction. A correction is a new revision; the earlier one becomes {@link #SUPERSEDED} and
 * confirmation starts again on the new one. The canonical vocabulary is defined in {@code
 * docs/state-catalogue.md}.
 */
public enum RevisionState {
  /** Submitted by the provider, no confirmation recorded yet. */
  OPEN,
  /** Customer confirmed first; awaiting the provider's confirmation. */
  CONFIRMED_BY_CUSTOMER,
  /** Provider confirmed first; awaiting the customer's confirmation. */
  CONFIRMED_BY_PROVIDER,
  /** Both parties confirmed the same revision; it is locked and immutable. Terminal. */
  LOCKED,
  /** A newer revision replaced this one before it was locked. Terminal. */
  SUPERSEDED
}
