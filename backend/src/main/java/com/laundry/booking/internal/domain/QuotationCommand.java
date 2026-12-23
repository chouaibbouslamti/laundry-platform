package com.laundry.booking.internal.domain;

/** Commands that can move a quotation between {@link QuotationState}s. */
public enum QuotationCommand {
  /** Customer asks for a change or clarification; does not pause the expiry clock. */
  REQUEST_CHANGE,
  /** Customer accepts the current version. */
  ACCEPT,
  /** Customer rejects the quotation, or the provider declines to revise it. */
  REJECT,
  /** The validity window elapses. */
  EXPIRE,
  /**
   * Provider issues a newer version: the new quotation is {@code SENT} and this one becomes {@code
   * SUPERSEDED}. An {@code EXPIRED} version may also be superseded by a reissue while the request
   * is still open.
   */
  SUPERSEDE
}
