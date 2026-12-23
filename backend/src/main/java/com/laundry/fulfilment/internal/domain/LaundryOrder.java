package com.laundry.fulfilment.internal.domain;

import com.laundry.shared.IllegalTransitionException;
import java.util.Objects;

/**
 * Immutable aggregate state of a laundry order.
 *
 * <p>It stores four concerns separately so that none of them can overwrite another:
 *
 * <ul>
 *   <li>{@code state}: the canonical order state ({@link OrderState});
 *   <li>{@code hold}: a flag ({@link Hold}) that blocks progress and never changes the state;
 *   <li>{@code paymentStatus}: whether cash has been recorded ({@link PaymentStatus});
 *   <li>{@code processingStep}: how many processing steps have been completed.
 * </ul>
 *
 * <p>All changes go through pure methods that return a new instance or throw {@link
 * com.laundry.shared.IllegalTransitionException}; the record itself is never mutated.
 */
public record LaundryOrder(
    OrderState state, Hold hold, PaymentStatus paymentStatus, int processingStep) {

  /** Rejects combinations the canonical machine can never produce. */
  public LaundryOrder {
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(hold, "hold");
    Objects.requireNonNull(paymentStatus, "paymentStatus");
    if (processingStep < 0) {
      throw new IllegalArgumentException("processingStep must be >= 0");
    }
    if (state == OrderState.COMPLETED && paymentStatus != PaymentStatus.PAID) {
      throw new IllegalArgumentException("A completed order must be paid");
    }
  }

  /** The order created when a quotation is accepted: awaiting collection, unpaid, no step done. */
  public static LaundryOrder initial() {
    return new LaundryOrder(OrderState.AWAITING_COLLECTION, Hold.NONE, PaymentStatus.UNPAID, 0);
  }

  /**
   * Applies one progress command.
   *
   * @throws com.laundry.shared.IllegalTransitionException if the order is on hold, the command is
   *     not allowed in the current state, payment is missing for {@code CONFIRM_DELIVERY}, cash was
   *     already recorded, or the step counter is not applicable
   */
  public LaundryOrder apply(OrderCommand command) {
    return OrderStateMachine.transition(this, command);
  }

  /** Places a dispute or admin hold without changing state, payment status or step. */
  public LaundryOrder placeHold(Hold newHold) {
    Objects.requireNonNull(newHold, "newHold");
    if (newHold == Hold.NONE) {
      throw new IllegalArgumentException("Use liftHold() to clear an active hold");
    }
    if (hold != Hold.NONE) {
      throw new IllegalTransitionException("Order already has an active hold: " + hold);
    }
    return new LaundryOrder(state, newHold, paymentStatus, processingStep);
  }

  /** Lifts the active hold; the order resumes exactly where it stopped. */
  public LaundryOrder liftHold() {
    if (hold == Hold.NONE) {
      throw new IllegalTransitionException("Order has no active hold to lift");
    }
    return new LaundryOrder(state, Hold.NONE, paymentStatus, processingStep);
  }

  /** True in {@code COMPLETED} or {@code CANCELLED}; no progress command is accepted there. */
  public boolean isTerminal() {
    return OrderStateMachine.isTerminal(state);
  }
}
