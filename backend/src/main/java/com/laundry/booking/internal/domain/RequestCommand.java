package com.laundry.booking.internal.domain;

/** Commands that can move a laundry request between {@link RequestState}s. */
public enum RequestCommand {
  /** Provider accepts a submitted request. */
  ACCEPT_REQUEST,
  /** Provider declines a submitted request. */
  DECLINE_REQUEST,
  /** Customer cancels an open request before it is converted into an order. */
  CANCEL_REQUEST,
  /** The request's validity elapses before conversion. */
  EXPIRE_REQUEST,
  /** An accepted quotation turns the request into an order in the same transaction. */
  CONVERT
}
