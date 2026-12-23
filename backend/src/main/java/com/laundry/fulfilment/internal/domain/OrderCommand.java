package com.laundry.fulfilment.internal.domain;

/** Commands that can move, or make progress on, a {@link LaundryOrder}. */
public enum OrderCommand {
  /** Pickup or drop-off confirmed; custody opens and the provider receives the items. */
  COLLECT,
  /**
   * Customer or provider cancels. Before collection the order closes directly as {@code CANCELLED};
   * after collection it enters {@code RETURNING} so the items are handed back first.
   */
  CANCEL,
  /**
   * Custody submits an inventory revision. From {@code AWAITING_INTAKE} it starts confirmation;
   * from {@code AWAITING_CONFIRMATION} it records a corrected revision (a self-loop that restarts
   * dual confirmation).
   */
  SUBMIT_INVENTORY_REVISION,
  /** Dual confirmation locked the revision and its price matches the accepted quotation. */
  LOCK_INVENTORY_SAME_PRICE,
  /** Dual confirmation locked the revision and its price differs from the accepted quotation. */
  LOCK_INVENTORY_PRICE_CHANGED,
  /** Customer approved the price difference; processing may start. */
  APPROVE_PRICE_CHANGE,
  /** Customer refused the price difference; the items go back. */
  REFUSE_PRICE_CHANGE,
  /** Provider starts the first processing step. */
  START_PROCESSING,
  /** Provider completed one more processing step; keeps the order in {@code IN_PROCESSING}. */
  ADVANCE_PROCESSING_STEP,
  /** Return inspection passed, or was recorded with findings; items are ready to return. */
  PASS_RETURN_INSPECTION,
  /** Items were handed over to the customer. */
  HAND_OVER,
  /** Cash was recorded at handover; changes payment status only. */
  RECORD_CASH_PAYMENT,
  /**
   * The 48-hour confirmation window elapsed; moves to {@code DELIVERY_UNCONFIRMED}, never to
   * completed.
   */
  EXPIRE_DELIVERY_CONFIRMATION,
  /** Customer (or an admin, from the review queue) confirms delivery; requires payment first. */
  CONFIRM_DELIVERY,
  /** Provider handed the items back after a post-collection cancellation. */
  HAND_BACK_ITEMS
}
