package com.laundry.booking.internal.domain;

/**
 * States of a laundry request: the customer's declaration before any order exists.
 *
 * <p>The canonical vocabulary is defined in {@code docs/state-catalogue.md}. Only the states (not
 * the implementation enum names) are part of the domain contract.
 */
public enum RequestState {
  /** Customer submitted the request; the provider has not accepted or declined it yet. */
  SUBMITTED,
  /** Provider accepted the request; quotations can be sent and negotiated. */
  ACCEPTED,
  /** Provider declined the request. Terminal. */
  DECLINED,
  /** Customer cancelled the request before an order was created. Terminal. */
  CANCELLED,
  /** No accepted quotation before the request expired. Terminal. */
  EXPIRED,
  /** An accepted quotation created an order in the same transaction. Terminal. */
  CONVERTED
}
