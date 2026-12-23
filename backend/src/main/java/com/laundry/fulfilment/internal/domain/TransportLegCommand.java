package com.laundry.fulfilment.internal.domain;

/** Commands that can move a transport leg between {@link TransportLegState}s. */
public enum TransportLegCommand {
  /** Book a slot and an assignee for a planned leg. */
  SCHEDULE,
  /** The assignee starts travelling. */
  START,
  /** The assignee arrives at the pickup or delivery point. */
  ARRIVE,
  /** The leg finished successfully. */
  COMPLETE,
  /** The leg failed before completion. */
  FAIL,
  /** Cancel a leg before it started travelling. */
  CANCEL
}
