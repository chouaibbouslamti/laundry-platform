package com.laundry.fulfilment.internal.domain;

import com.laundry.shared.IllegalTransitionException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Pure state machine for a laundry order, implementing the canonical diagram of the plan.
 *
 * <p>The table below contains only commands that change {@link OrderState}. Two commands change
 * fields other than state and are handled by {@link #transition(LaundryOrder, OrderCommand)}:
 *
 * <ul>
 *   <li>{@code ADVANCE_PROCESSING_STEP}: allowed in {@code IN_PROCESSING}; increments {@code
 *       processingStep} by one and keeps the state.
 *   <li>{@code RECORD_CASH_PAYMENT}: allowed in {@code READY_FOR_RETURN}, {@code DELIVERED_PENDING}
 *       or {@code DELIVERY_UNCONFIRMED} while unpaid; moves payment from {@code UNPAID} to {@code
 *       PAID} and keeps the state.
 * </ul>
 *
 * <p>Guards applied around the table:
 *
 * <ul>
 *   <li>A non-{@code NONE} hold rejects every command before anything else happens.
 *   <li>{@code CONFIRM_DELIVERY} requires {@code PAID}; the diagram's "confirmed and paid" edge is
 *       therefore two separate facts that must both hold.
 *   <li>Delivery timeout moves to {@code DELIVERY_UNCONFIRMED} and never auto-completes; only an
 *       explicit {@code CONFIRM_DELIVERY} completes the order.
 * </ul>
 *
 * <p>No Spring, clock, database or random source is used: the result depends only on the arguments.
 */
public final class OrderStateMachine {

  private static final Map<OrderState, Map<OrderCommand, OrderState>> TRANSITIONS =
      buildTransitions();

  /** States from which cash may be recorded (at handover or later while the order is open). */
  private static final Set<OrderState> PAYMENT_RECORDABLE_STATES =
      EnumSet.of(
          OrderState.READY_FOR_RETURN,
          OrderState.DELIVERED_PENDING,
          OrderState.DELIVERY_UNCONFIRMED);

  private OrderStateMachine() {}

  public static OrderState initialState() {
    return OrderState.AWAITING_COLLECTION;
  }

  /**
   * Whether {@code command} changes state from {@code from} according to the transition table.
   *
   * <p>Commands that keep the state ({@code ADVANCE_PROCESSING_STEP}, {@code RECORD_CASH_PAYMENT})
   * and guards (hold, payment status) are applied by {@link #transition(LaundryOrder,
   * OrderCommand)}; use {@link LaundryOrder#apply(OrderCommand)} for a full decision.
   */
  public static boolean canTransition(OrderState from, OrderCommand command) {
    return TRANSITIONS.get(from).containsKey(command);
  }

  /** State-changing commands accepted in {@code from}; empty for a terminal state. */
  public static Set<OrderCommand> allowedCommands(OrderState from) {
    return TRANSITIONS.get(from).keySet();
  }

  /** True for {@code COMPLETED} and {@code CANCELLED}: no state-changing outgoing edge exists. */
  public static boolean isTerminal(OrderState state) {
    return TRANSITIONS.get(state).isEmpty();
  }

  /**
   * Applies {@code command} to {@code order} and returns the resulting order.
   *
   * @throws IllegalTransitionException if a hold is active, the command is illegal in the current
   *     state, payment is missing, or the payment/step command does not apply
   */
  public static LaundryOrder transition(LaundryOrder order, OrderCommand command) {
    Objects.requireNonNull(order, "order");
    Objects.requireNonNull(command, "command");
    if (order.hold() != Hold.NONE) {
      throw new IllegalTransitionException(
          "Order is on hold (" + order.hold() + "): " + command + " is blocked");
    }
    return switch (command) {
      case ADVANCE_PROCESSING_STEP -> advanceProcessingStep(order);
      case RECORD_CASH_PAYMENT -> recordCashPayment(order);
      default -> stateTransition(order, command);
    };
  }

  private static LaundryOrder advanceProcessingStep(LaundryOrder order) {
    if (order.state() != OrderState.IN_PROCESSING) {
      throw new IllegalTransitionException(
          "Order: ADVANCE_PROCESSING_STEP is not allowed in state " + order.state());
    }
    return new LaundryOrder(
        order.state(),
        order.hold(),
        order.paymentStatus(),
        Math.addExact(order.processingStep(), 1));
  }

  private static LaundryOrder recordCashPayment(LaundryOrder order) {
    if (order.paymentStatus() == PaymentStatus.PAID) {
      throw new IllegalTransitionException("Order: cash payment is already recorded");
    }
    if (!PAYMENT_RECORDABLE_STATES.contains(order.state())) {
      throw new IllegalTransitionException(
          "Order: RECORD_CASH_PAYMENT is not allowed in state " + order.state());
    }
    return new LaundryOrder(
        order.state(), order.hold(), PaymentStatus.PAID, order.processingStep());
  }

  private static LaundryOrder stateTransition(LaundryOrder order, OrderCommand command) {
    OrderState next = TRANSITIONS.get(order.state()).get(command);
    if (next == null) {
      throw new IllegalTransitionException(
          "Order: " + command + " is not allowed in state " + order.state());
    }
    if (next == OrderState.COMPLETED && order.paymentStatus() != PaymentStatus.PAID) {
      throw new IllegalTransitionException(
          "Order: CONFIRM_DELIVERY requires payment to be recorded first");
    }
    return new LaundryOrder(next, order.hold(), order.paymentStatus(), order.processingStep());
  }

  private static Map<OrderState, Map<OrderCommand, OrderState>> buildTransitions() {
    EnumMap<OrderState, Map<OrderCommand, OrderState>> transitions =
        new EnumMap<>(OrderState.class);
    transitions.put(
        OrderState.AWAITING_COLLECTION,
        Map.of(
            OrderCommand.COLLECT, OrderState.AWAITING_INTAKE,
            OrderCommand.CANCEL, OrderState.CANCELLED));
    transitions.put(
        OrderState.AWAITING_INTAKE,
        Map.of(
            OrderCommand.SUBMIT_INVENTORY_REVISION, OrderState.AWAITING_CONFIRMATION,
            OrderCommand.CANCEL, OrderState.RETURNING));
    transitions.put(
        OrderState.AWAITING_CONFIRMATION,
        Map.of(
            OrderCommand.SUBMIT_INVENTORY_REVISION, OrderState.AWAITING_CONFIRMATION,
            OrderCommand.LOCK_INVENTORY_SAME_PRICE, OrderState.AWAITING_PROCESSING,
            OrderCommand.LOCK_INVENTORY_PRICE_CHANGED, OrderState.AWAITING_PRICE_APPROVAL,
            OrderCommand.CANCEL, OrderState.RETURNING));
    transitions.put(
        OrderState.AWAITING_PRICE_APPROVAL,
        Map.of(
            OrderCommand.APPROVE_PRICE_CHANGE, OrderState.AWAITING_PROCESSING,
            OrderCommand.REFUSE_PRICE_CHANGE, OrderState.RETURNING));
    transitions.put(
        OrderState.AWAITING_PROCESSING,
        Map.of(OrderCommand.START_PROCESSING, OrderState.IN_PROCESSING));
    transitions.put(
        OrderState.IN_PROCESSING,
        Map.of(OrderCommand.PASS_RETURN_INSPECTION, OrderState.READY_FOR_RETURN));
    transitions.put(
        OrderState.READY_FOR_RETURN, Map.of(OrderCommand.HAND_OVER, OrderState.DELIVERED_PENDING));
    transitions.put(
        OrderState.DELIVERED_PENDING,
        Map.of(
            OrderCommand.EXPIRE_DELIVERY_CONFIRMATION, OrderState.DELIVERY_UNCONFIRMED,
            OrderCommand.CONFIRM_DELIVERY, OrderState.COMPLETED));
    transitions.put(
        OrderState.DELIVERY_UNCONFIRMED,
        Map.of(OrderCommand.CONFIRM_DELIVERY, OrderState.COMPLETED));
    transitions.put(
        OrderState.RETURNING, Map.of(OrderCommand.HAND_BACK_ITEMS, OrderState.CANCELLED));
    transitions.put(OrderState.COMPLETED, Map.of());
    transitions.put(OrderState.CANCELLED, Map.of());
    return Collections.unmodifiableMap(transitions);
  }
}
