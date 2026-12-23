package com.laundry.fulfilment;

import static com.laundry.fulfilment.internal.domain.OrderCommand.ADVANCE_PROCESSING_STEP;
import static com.laundry.fulfilment.internal.domain.OrderCommand.APPROVE_PRICE_CHANGE;
import static com.laundry.fulfilment.internal.domain.OrderCommand.CANCEL;
import static com.laundry.fulfilment.internal.domain.OrderCommand.COLLECT;
import static com.laundry.fulfilment.internal.domain.OrderCommand.CONFIRM_DELIVERY;
import static com.laundry.fulfilment.internal.domain.OrderCommand.EXPIRE_DELIVERY_CONFIRMATION;
import static com.laundry.fulfilment.internal.domain.OrderCommand.HAND_BACK_ITEMS;
import static com.laundry.fulfilment.internal.domain.OrderCommand.HAND_OVER;
import static com.laundry.fulfilment.internal.domain.OrderCommand.LOCK_INVENTORY_PRICE_CHANGED;
import static com.laundry.fulfilment.internal.domain.OrderCommand.LOCK_INVENTORY_SAME_PRICE;
import static com.laundry.fulfilment.internal.domain.OrderCommand.PASS_RETURN_INSPECTION;
import static com.laundry.fulfilment.internal.domain.OrderCommand.RECORD_CASH_PAYMENT;
import static com.laundry.fulfilment.internal.domain.OrderCommand.REFUSE_PRICE_CHANGE;
import static com.laundry.fulfilment.internal.domain.OrderCommand.START_PROCESSING;
import static com.laundry.fulfilment.internal.domain.OrderCommand.SUBMIT_INVENTORY_REVISION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.fulfilment.internal.domain.Hold;
import com.laundry.fulfilment.internal.domain.LaundryOrder;
import com.laundry.fulfilment.internal.domain.OrderCommand;
import com.laundry.fulfilment.internal.domain.OrderState;
import com.laundry.fulfilment.internal.domain.OrderStateMachine;
import com.laundry.fulfilment.internal.domain.PaymentStatus;
import com.laundry.shared.IllegalTransitionException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Example tests for the canonical order state machine (one test per rule or edge). */
class OrderStateMachineTest {

  @Test
  void initialOrderAwaitsCollectionUnpaidWithoutStep() {
    LaundryOrder order = LaundryOrder.initial();

    assertThat(order.state()).isEqualTo(OrderState.AWAITING_COLLECTION);
    assertThat(order.hold()).isEqualTo(Hold.NONE);
    assertThat(order.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
    assertThat(order.processingStep()).isZero();
    assertThat(OrderStateMachine.initialState()).isEqualTo(OrderState.AWAITING_COLLECTION);
  }

  @Test
  void canonicalPathWithSamePriceCompletesAfterCashIsRecorded() {
    LaundryOrder readyForReturn =
        LaundryOrder.initial()
            .apply(COLLECT)
            .apply(SUBMIT_INVENTORY_REVISION)
            .apply(LOCK_INVENTORY_SAME_PRICE)
            .apply(START_PROCESSING)
            .apply(ADVANCE_PROCESSING_STEP)
            .apply(PASS_RETURN_INSPECTION);
    assertThat(readyForReturn.state()).isEqualTo(OrderState.READY_FOR_RETURN);
    assertThat(readyForReturn.processingStep()).isEqualTo(1);

    LaundryOrder pending = readyForReturn.apply(HAND_OVER);
    assertThat(pending.state()).isEqualTo(OrderState.DELIVERED_PENDING);
    assertThat(pending.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
    assertThatThrownBy(() -> pending.apply(CONFIRM_DELIVERY))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("payment");

    LaundryOrder paid = pending.apply(RECORD_CASH_PAYMENT);
    assertThat(paid.state()).isEqualTo(OrderState.DELIVERED_PENDING);
    assertThat(paid.paymentStatus()).isEqualTo(PaymentStatus.PAID);

    LaundryOrder completed = paid.apply(CONFIRM_DELIVERY);
    assertThat(completed.state()).isEqualTo(OrderState.COMPLETED);
    assertThat(completed.paymentStatus()).isEqualTo(PaymentStatus.PAID);
    assertThat(completed.processingStep()).isEqualTo(1);
    assertThat(completed.isTerminal()).isTrue();
  }

  @Test
  void cashCanBeRecordedWhenItemsAreReadyOrAfterHandover() {
    LaundryOrder paidBeforeHandover = readyForReturn().apply(RECORD_CASH_PAYMENT);
    LaundryOrder paidAfterHandover = readyForReturn().apply(HAND_OVER).apply(RECORD_CASH_PAYMENT);

    assertThat(paidBeforeHandover.apply(HAND_OVER)).isEqualTo(paidAfterHandover);
    assertThat(paidAfterHandover.state()).isEqualTo(OrderState.DELIVERED_PENDING);
    assertThat(paidAfterHandover.paymentStatus()).isEqualTo(PaymentStatus.PAID);
  }

  @Test
  void cashCannotBeRecordedTwiceOrBeforeHandoverIsNear() {
    assertThatThrownBy(() -> awaitingConfirmation().apply(RECORD_CASH_PAYMENT))
        .isInstanceOf(IllegalTransitionException.class);

    LaundryOrder paid = readyForReturn().apply(RECORD_CASH_PAYMENT);
    assertThatThrownBy(() -> paid.apply(RECORD_CASH_PAYMENT))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("already recorded");
  }

  @Test
  void priceDifferenceNeedsCustomerApprovalBeforeProcessing() {
    LaundryOrder approval = awaitingConfirmation().apply(LOCK_INVENTORY_PRICE_CHANGED);
    assertThat(approval.state()).isEqualTo(OrderState.AWAITING_PRICE_APPROVAL);
    assertThatThrownBy(() -> approval.apply(START_PROCESSING))
        .isInstanceOf(IllegalTransitionException.class);

    LaundryOrder processing = approval.apply(APPROVE_PRICE_CHANGE);
    assertThat(processing.state()).isEqualTo(OrderState.AWAITING_PROCESSING);
  }

  @Test
  void refusingPriceChangeReturnsItemsBeforeCancelling() {
    LaundryOrder returning =
        awaitingConfirmation().apply(LOCK_INVENTORY_PRICE_CHANGED).apply(REFUSE_PRICE_CHANGE);
    assertThat(returning.state()).isEqualTo(OrderState.RETURNING);
    assertThat(returning.isTerminal()).isFalse();

    LaundryOrder cancelled = returning.apply(HAND_BACK_ITEMS);
    assertThat(cancelled.state()).isEqualTo(OrderState.CANCELLED);
    assertThat(cancelled.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
    assertThat(cancelled.isTerminal()).isTrue();
  }

  @Test
  void aNewInventoryRevisionRestartsConfirmationInPlace() {
    LaundryOrder confirmation = awaitingConfirmation();

    LaundryOrder corrected = confirmation.apply(SUBMIT_INVENTORY_REVISION);

    assertThat(corrected).isEqualTo(confirmation);
    assertThat(corrected.state()).isEqualTo(OrderState.AWAITING_CONFIRMATION);
  }

  @Test
  void cancellingBeforeCollectionClosesDirectly() {
    LaundryOrder cancelled = LaundryOrder.initial().apply(CANCEL);

    assertThat(cancelled.state()).isEqualTo(OrderState.CANCELLED);
    assertThat(cancelled.isTerminal()).isTrue();
  }

  @Test
  void cancellingAfterCollectionMustHandItemsBackFirst() {
    for (LaundryOrder order : List.of(awaitingIntake(), awaitingConfirmation())) {
      LaundryOrder returning = order.apply(CANCEL);
      assertThat(returning.state()).isEqualTo(OrderState.RETURNING);
      assertThat(returning.isTerminal()).isFalse();
      assertThatThrownBy(() -> returning.apply(CONFIRM_DELIVERY))
          .isInstanceOf(IllegalTransitionException.class);

      assertThat(returning.apply(HAND_BACK_ITEMS).state()).isEqualTo(OrderState.CANCELLED);
    }
  }

  @Test
  void processingCannotBeCancelledOnceItHasStarted() {
    LaundryOrder awaitingProcessing = awaitingConfirmation().apply(LOCK_INVENTORY_SAME_PRICE);
    assertThatThrownBy(() -> awaitingProcessing.apply(CANCEL))
        .isInstanceOf(IllegalTransitionException.class);

    LaundryOrder processing = awaitingProcessing.apply(START_PROCESSING);
    assertThatThrownBy(() -> processing.apply(CANCEL))
        .isInstanceOf(IllegalTransitionException.class);
    assertThatThrownBy(() -> processing.apply(HAND_BACK_ITEMS))
        .isInstanceOf(IllegalTransitionException.class);
  }

  @Test
  void deliveryTimeoutMovesToReviewQueueAndNeverAutoConfirms() {
    LaundryOrder paidPending = readyForReturn().apply(RECORD_CASH_PAYMENT).apply(HAND_OVER);

    LaundryOrder unconfirmed = paidPending.apply(EXPIRE_DELIVERY_CONFIRMATION);
    assertThat(unconfirmed.state()).isEqualTo(OrderState.DELIVERY_UNCONFIRMED);
    assertThat(unconfirmed.paymentStatus()).isEqualTo(PaymentStatus.PAID);
    assertThat(unconfirmed.isTerminal()).isFalse();
    assertThatThrownBy(() -> unconfirmed.apply(EXPIRE_DELIVERY_CONFIRMATION))
        .isInstanceOf(IllegalTransitionException.class);

    LaundryOrder confirmed = unconfirmed.apply(CONFIRM_DELIVERY);
    assertThat(confirmed.state()).isEqualTo(OrderState.COMPLETED);
  }

  @Test
  void anUnconfirmedDeliveryStillNeedsPaymentBeforeItCanComplete() {
    LaundryOrder unconfirmed =
        readyForReturn().apply(HAND_OVER).apply(EXPIRE_DELIVERY_CONFIRMATION);
    assertThat(unconfirmed.state()).isEqualTo(OrderState.DELIVERY_UNCONFIRMED);
    assertThat(unconfirmed.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
    assertThatThrownBy(() -> unconfirmed.apply(CONFIRM_DELIVERY))
        .isInstanceOf(IllegalTransitionException.class);

    LaundryOrder paid = unconfirmed.apply(RECORD_CASH_PAYMENT);
    assertThat(paid.state()).isEqualTo(OrderState.DELIVERY_UNCONFIRMED);
    assertThat(paid.paymentStatus()).isEqualTo(PaymentStatus.PAID);
    assertThat(paid.apply(CONFIRM_DELIVERY).state()).isEqualTo(OrderState.COMPLETED);
  }

  @Test
  void holdBlocksCommandsAndResumesAtTheExactStep() {
    LaundryOrder processing = inProcessingWithOneStep();

    LaundryOrder held = processing.placeHold(Hold.DISPUTE);

    assertThat(held.state()).isEqualTo(OrderState.IN_PROCESSING);
    assertThat(held.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
    assertThat(held.processingStep()).isEqualTo(1);
    assertThatThrownBy(() -> held.apply(ADVANCE_PROCESSING_STEP))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("hold");
    assertThatThrownBy(() -> held.apply(PASS_RETURN_INSPECTION))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("hold");

    LaundryOrder resumed = held.liftHold();
    assertThat(resumed).isEqualTo(processing);
    LaundryOrder next = resumed.apply(ADVANCE_PROCESSING_STEP);
    assertThat(next.state()).isEqualTo(OrderState.IN_PROCESSING);
    assertThat(next.processingStep()).isEqualTo(2);
    assertThat(next.apply(PASS_RETURN_INSPECTION).state()).isEqualTo(OrderState.READY_FOR_RETURN);
  }

  @Test
  void holdAlsoBlocksPaymentAndOnlyOneHoldCanBeActive() {
    LaundryOrder heldAtHandover = readyForReturn().placeHold(Hold.ADMIN);

    assertThatThrownBy(() -> heldAtHandover.apply(RECORD_CASH_PAYMENT))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("hold");
    assertThatThrownBy(() -> heldAtHandover.apply(HAND_OVER))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("hold");
    assertThatThrownBy(() -> heldAtHandover.placeHold(Hold.DISPUTE))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("hold");
    assertThatThrownBy(() -> readyForReturn().liftHold())
        .isInstanceOf(IllegalTransitionException.class);
  }

  @Test
  void holdOnATerminalOrderKeepsItTerminalWithoutRewritingHistory() {
    LaundryOrder completed = completedOrder();

    LaundryOrder held = completed.placeHold(Hold.ADMIN);

    assertThat(held.state()).isEqualTo(OrderState.COMPLETED);
    assertThat(held.paymentStatus()).isEqualTo(PaymentStatus.PAID);
    assertThatThrownBy(() -> held.apply(CONFIRM_DELIVERY))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("hold");
    assertThat(held.liftHold()).isEqualTo(completed);
  }

  @Test
  void processingStepAdvancesOnlyWhileInProcessing() {
    LaundryOrder awaitingProcessing = awaitingConfirmation().apply(LOCK_INVENTORY_SAME_PRICE);
    assertThatThrownBy(() -> awaitingProcessing.apply(ADVANCE_PROCESSING_STEP))
        .isInstanceOf(IllegalTransitionException.class);

    LaundryOrder processing = awaitingProcessing.apply(START_PROCESSING);
    assertThat(processing.apply(ADVANCE_PROCESSING_STEP).processingStep()).isEqualTo(1);
    LaundryOrder twoSteps =
        processing.apply(ADVANCE_PROCESSING_STEP).apply(ADVANCE_PROCESSING_STEP);
    assertThat(twoSteps.processingStep()).isEqualTo(2);
    assertThat(twoSteps.state()).isEqualTo(OrderState.IN_PROCESSING);

    LaundryOrder ready = twoSteps.apply(PASS_RETURN_INSPECTION);
    assertThat(ready.processingStep()).isEqualTo(2);
    assertThatThrownBy(() -> ready.apply(ADVANCE_PROCESSING_STEP))
        .isInstanceOf(IllegalTransitionException.class);
  }

  @Test
  void terminalStatesRejectEveryProgressCommand() {
    for (LaundryOrder terminal : List.of(completedOrder(), cancelledOrder())) {
      assertThat(terminal.isTerminal()).isTrue();
      assertThat(OrderStateMachine.isTerminal(terminal.state())).isTrue();
      for (OrderCommand command : OrderCommand.values()) {
        assertThatThrownBy(() -> terminal.apply(command))
            .as("command %s on %s", command, terminal.state())
            .isInstanceOf(IllegalTransitionException.class);
      }
    }
  }

  private static LaundryOrder awaitingIntake() {
    return LaundryOrder.initial().apply(COLLECT);
  }

  private static LaundryOrder awaitingConfirmation() {
    return awaitingIntake().apply(SUBMIT_INVENTORY_REVISION);
  }

  private static LaundryOrder inProcessingWithOneStep() {
    return awaitingConfirmation()
        .apply(LOCK_INVENTORY_SAME_PRICE)
        .apply(START_PROCESSING)
        .apply(ADVANCE_PROCESSING_STEP);
  }

  private static LaundryOrder readyForReturn() {
    return inProcessingWithOneStep().apply(PASS_RETURN_INSPECTION);
  }

  private static LaundryOrder completedOrder() {
    return readyForReturn().apply(RECORD_CASH_PAYMENT).apply(HAND_OVER).apply(CONFIRM_DELIVERY);
  }

  private static LaundryOrder cancelledOrder() {
    return awaitingIntake().apply(CANCEL).apply(HAND_BACK_ITEMS);
  }
}
