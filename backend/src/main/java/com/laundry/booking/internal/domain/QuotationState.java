package com.laundry.booking.internal.domain;

/**
 * States of a versioned quotation.
 *
 * <p>Each new version is a separate quotation tied to the same request. At most one quotation per
 * request may be in {@link #SENT} (enforced by a partial unique index in the schema, not by this
 * enum).
 */
public enum QuotationState {
  /** Current version offered to the customer; the expiry clock is running. */
  SENT,
  /** Customer asked for a change or clarification; the expiry clock keeps running. */
  CHANGE_REQUESTED,
  /** A newer version replaced this one. Terminal. */
  SUPERSEDED,
  /** Validity elapsed before acceptance; only a reissued new version may supersede it. */
  EXPIRED,
  /** Customer rejected or provider declined to revise. Terminal. */
  REJECTED,
  /** Customer accepted this version; its terms are frozen. Terminal. */
  ACCEPTED
}
