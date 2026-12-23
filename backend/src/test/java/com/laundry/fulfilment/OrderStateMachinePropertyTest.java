package com.laundry.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.fulfilment.internal.domain.Hold;
import com.laundry.fulfilment.internal.domain.LaundryOrder;
import com.laundry.fulfilment.internal.domain.OrderCommand;
import com.laundry.fulfilment.internal.domain.OrderState;
import com.laundry.fulfilment.internal.domain.PaymentStatus;
import com.laundry.shared.IllegalTransitionException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.Size;

/**
 * Property-based tests for the order machine.
 *
 * <p>Each try generates a random list of commands and folds it over a fresh order. Illegal commands
 * are rejected by the machine and leave the order untouched, just as a failed API command would.
 * The invariants are checked after every single step.
 */
class OrderStateMachinePropertyTest {

  /** States in which payment cannot have been recorded yet. */
  private static final Set<OrderState> BEFORE_HANDOVER =
      EnumSet.of(
          OrderState.AWAITING_COLLECTION,
          OrderState.AWAITING_INTAKE,
          OrderState.AWAITING_CONFIRMATION,
          OrderState.AWAITING_PRICE_APPROVAL,
          OrderState.AWAITING_PROCESSING,
          OrderState.IN_PROCESSING,
          OrderState.RETURNING,
          OrderState.CANCELLED);

  /** States in which no processing step can have been carried out yet. */
  private static final Set<OrderState> BEFORE_PROCESSING =
      EnumSet.of(
          OrderState.AWAITING_COLLECTION,
          OrderState.AWAITING_INTAKE,
          OrderState.AWAITING_CONFIRMATION,
          OrderState.AWAITING_PRICE_APPROVAL,
          OrderState.AWAITING_PROCESSING,
          OrderState.RETURNING,
          OrderState.CANCELLED);

  @Property(tries = 10_000)
  void randomCommandSequencesNeverLeaveTheLegalStateSpace(
      @ForAll @Size(max = 40) List<OrderCommand> commands) {
    LaundryOrder order = LaundryOrder.initial();
    assertInvariants(order);

    for (OrderCommand command : commands) {
      LaundryOrder before = order;
      order = applyOrReject(before, command);
      assertInvariants(order);

      // A progress command never places or lifts a hold.
      assertThat(order.hold()).isEqualTo(before.hold());

      if (order.state() != before.state()) {
        assertThat(before.hold()).isEqualTo(Hold.NONE);
        assertThat(order.paymentStatus()).isEqualTo(before.paymentStatus());
        assertThat(order.processingStep()).isEqualTo(before.processingStep());
      }
      if (order.paymentStatus() != before.paymentStatus()) {
        assertThat(before.hold()).isEqualTo(Hold.NONE);
        assertThat(command).isEqualTo(OrderCommand.RECORD_CASH_PAYMENT);
        assertThat(before.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(order.paymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(order.state()).isEqualTo(before.state());
        assertThat(order.processingStep()).isEqualTo(before.processingStep());
      }
      if (order.processingStep() != before.processingStep()) {
        assertThat(before.hold()).isEqualTo(Hold.NONE);
        assertThat(command).isEqualTo(OrderCommand.ADVANCE_PROCESSING_STEP);
        assertThat(before.state()).isEqualTo(OrderState.IN_PROCESSING);
        assertThat(order.state()).isEqualTo(OrderState.IN_PROCESSING);
        assertThat(order.processingStep()).isEqualTo(before.processingStep() + 1);
      }
      if (order.state() == OrderState.COMPLETED && before.state() != OrderState.COMPLETED) {
        assertThat(command).isEqualTo(OrderCommand.CONFIRM_DELIVERY);
        assertThat(before.paymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(before.state())
            .isIn(OrderState.DELIVERED_PENDING, OrderState.DELIVERY_UNCONFIRMED);
      }
    }
  }

  @Property(tries = 2_000)
  void aHoldBlocksEveryCommandAndNeverChangesTheOrder(
      @ForAll @Size(max = 30) List<OrderCommand> prefix, @ForAll("activeHolds") Hold hold) {
    LaundryOrder reached = applyAll(LaundryOrder.initial(), prefix);

    LaundryOrder held = reached.placeHold(hold);

    assertThat(held.state()).isEqualTo(reached.state());
    assertThat(held.paymentStatus()).isEqualTo(reached.paymentStatus());
    assertThat(held.processingStep()).isEqualTo(reached.processingStep());
    assertThat(held.hold()).isEqualTo(hold);
    for (OrderCommand command : OrderCommand.values()) {
      assertThatThrownBy(() -> held.apply(command))
          .as("command %s while held", command)
          .isInstanceOf(IllegalTransitionException.class)
          .hasMessageContaining("hold");
    }
    assertThatThrownBy(() -> held.placeHold(Hold.DISPUTE))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("hold");

    LaundryOrder resumed = held.liftHold();
    assertThat(resumed).isEqualTo(reached);
    assertThatThrownBy(resumed::liftHold).isInstanceOf(IllegalTransitionException.class);
  }

  @Provide
  Arbitrary<Hold> activeHolds() {
    return Arbitraries.of(Hold.DISPUTE, Hold.ADMIN);
  }

  private static void assertInvariants(LaundryOrder order) {
    assertThat(order.state()).isNotNull();
    assertThat(order.hold()).isNotNull();
    assertThat(order.paymentStatus()).isNotNull();
    assertThat(order.processingStep()).isNotNegative();

    if (order.state() == OrderState.COMPLETED) {
      assertThat(order.paymentStatus()).isEqualTo(PaymentStatus.PAID);
    }
    if (order.paymentStatus() == PaymentStatus.PAID) {
      assertThat(order.state())
          .isIn(
              OrderState.READY_FOR_RETURN,
              OrderState.DELIVERED_PENDING,
              OrderState.DELIVERY_UNCONFIRMED,
              OrderState.COMPLETED);
    }
    if (BEFORE_HANDOVER.contains(order.state())) {
      assertThat(order.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
    }
    if (BEFORE_PROCESSING.contains(order.state())) {
      assertThat(order.processingStep()).isZero();
    }
    if (order.processingStep() > 0) {
      assertThat(order.state())
          .isIn(
              OrderState.IN_PROCESSING,
              OrderState.READY_FOR_RETURN,
              OrderState.DELIVERED_PENDING,
              OrderState.DELIVERY_UNCONFIRMED,
              OrderState.COMPLETED);
    }
  }

  private static LaundryOrder applyAll(LaundryOrder start, List<OrderCommand> commands) {
    LaundryOrder order = start;
    for (OrderCommand command : commands) {
      order = applyOrReject(order, command);
    }
    return order;
  }

  private static LaundryOrder applyOrReject(LaundryOrder order, OrderCommand command) {
    try {
      return order.apply(command);
    } catch (IllegalTransitionException rejected) {
      return order;
    }
  }
}
