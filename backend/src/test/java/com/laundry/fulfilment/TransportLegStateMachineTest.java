package com.laundry.fulfilment;

import static com.laundry.fulfilment.internal.domain.TransportLegCommand.ARRIVE;
import static com.laundry.fulfilment.internal.domain.TransportLegCommand.CANCEL;
import static com.laundry.fulfilment.internal.domain.TransportLegCommand.COMPLETE;
import static com.laundry.fulfilment.internal.domain.TransportLegCommand.FAIL;
import static com.laundry.fulfilment.internal.domain.TransportLegCommand.SCHEDULE;
import static com.laundry.fulfilment.internal.domain.TransportLegCommand.START;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.fulfilment.internal.domain.TransportLegCommand;
import com.laundry.fulfilment.internal.domain.TransportLegState;
import com.laundry.fulfilment.internal.domain.TransportLegStateMachine;
import com.laundry.shared.IllegalTransitionException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Example tests for one transport leg, separate from the order machine. */
class TransportLegStateMachineTest {

  @Test
  void initialLegIsPlanned() {
    assertThat(TransportLegStateMachine.initialState()).isEqualTo(TransportLegState.PLANNED);
    assertThat(TransportLegStateMachine.isTerminal(TransportLegState.PLANNED)).isFalse();
  }

  @Test
  void happyPathRunsFromPlannedToDone() {
    TransportLegState state = TransportLegStateMachine.initialState();

    state = TransportLegStateMachine.transition(state, SCHEDULE);
    assertThat(state).isEqualTo(TransportLegState.SCHEDULED);
    state = TransportLegStateMachine.transition(state, START);
    assertThat(state).isEqualTo(TransportLegState.EN_ROUTE);
    state = TransportLegStateMachine.transition(state, ARRIVE);
    assertThat(state).isEqualTo(TransportLegState.ARRIVED);
    state = TransportLegStateMachine.transition(state, COMPLETE);
    assertThat(state).isEqualTo(TransportLegState.DONE);
    assertThat(TransportLegStateMachine.isTerminal(state)).isTrue();
  }

  @Test
  void aLegCanFailAfterItWasScheduledOrStartedOrArrived() {
    for (TransportLegState state :
        List.of(
            TransportLegState.SCHEDULED, TransportLegState.EN_ROUTE, TransportLegState.ARRIVED)) {
      assertThat(TransportLegStateMachine.transition(state, FAIL))
          .isEqualTo(TransportLegState.FAILED);
    }
    assertThatThrownBy(() -> TransportLegStateMachine.transition(TransportLegState.PLANNED, FAIL))
        .isInstanceOf(IllegalTransitionException.class);
    assertThatThrownBy(() -> TransportLegStateMachine.transition(TransportLegState.DONE, FAIL))
        .isInstanceOf(IllegalTransitionException.class);
  }

  @Test
  void aLegCanOnlyBeCancelledBeforeDeparture() {
    assertThat(TransportLegStateMachine.transition(TransportLegState.PLANNED, CANCEL))
        .isEqualTo(TransportLegState.CANCELLED);
    assertThat(TransportLegStateMachine.transition(TransportLegState.SCHEDULED, CANCEL))
        .isEqualTo(TransportLegState.CANCELLED);
    for (TransportLegState state : List.of(TransportLegState.EN_ROUTE, TransportLegState.ARRIVED)) {
      assertThatThrownBy(() -> TransportLegStateMachine.transition(state, CANCEL))
          .isInstanceOf(IllegalTransitionException.class);
    }
  }

  @Test
  void stepsCannotBeSkipped() {
    assertThatThrownBy(() -> TransportLegStateMachine.transition(TransportLegState.PLANNED, START))
        .isInstanceOf(IllegalTransitionException.class);
    assertThatThrownBy(() -> TransportLegStateMachine.transition(TransportLegState.PLANNED, ARRIVE))
        .isInstanceOf(IllegalTransitionException.class);
    assertThatThrownBy(
            () -> TransportLegStateMachine.transition(TransportLegState.EN_ROUTE, COMPLETE))
        .isInstanceOf(IllegalTransitionException.class);
  }

  @Test
  void terminalLegsRejectEveryCommand() {
    for (TransportLegState terminal :
        List.of(TransportLegState.DONE, TransportLegState.FAILED, TransportLegState.CANCELLED)) {
      assertThat(TransportLegStateMachine.isTerminal(terminal)).isTrue();
      assertThat(TransportLegStateMachine.allowedCommands(terminal)).isEmpty();
      for (TransportLegCommand command : TransportLegCommand.values()) {
        assertThatThrownBy(() -> TransportLegStateMachine.transition(terminal, command))
            .isInstanceOf(IllegalTransitionException.class);
      }
    }
  }
}
