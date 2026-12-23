package com.laundry.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.fulfilment.internal.domain.TransportLegCommand;
import com.laundry.fulfilment.internal.domain.TransportLegState;
import com.laundry.fulfilment.internal.domain.TransportLegStateMachine;
import com.laundry.shared.IllegalTransitionException;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;

/** Property-based tests for the transport leg state machine. */
class TransportLegStateMachinePropertyTest {

  @Property(tries = 10_000)
  void randomCommandSequencesNeverLeaveTheLegalStateSpace(
      @ForAll @Size(max = 40) List<TransportLegCommand> commands) {
    TransportLegState state = TransportLegStateMachine.initialState();

    for (TransportLegCommand command : commands) {
      TransportLegState current = state;
      if (TransportLegStateMachine.canTransition(current, command)) {
        TransportLegState next = TransportLegStateMachine.transition(current, command);
        if (next == TransportLegState.DONE) {
          assertThat(command).isEqualTo(TransportLegCommand.COMPLETE);
          assertThat(current).isEqualTo(TransportLegState.ARRIVED);
        }
        if (next == TransportLegState.FAILED) {
          assertThat(command).isEqualTo(TransportLegCommand.FAIL);
          assertThat(current)
              .isIn(
                  TransportLegState.SCHEDULED,
                  TransportLegState.EN_ROUTE,
                  TransportLegState.ARRIVED);
        }
        if (next == TransportLegState.CANCELLED) {
          assertThat(command).isEqualTo(TransportLegCommand.CANCEL);
          assertThat(current).isIn(TransportLegState.PLANNED, TransportLegState.SCHEDULED);
        }
        state = next;
      } else {
        assertThatThrownBy(() -> TransportLegStateMachine.transition(current, command))
            .isInstanceOf(IllegalTransitionException.class);
      }

      boolean terminal =
          state == TransportLegState.DONE
              || state == TransportLegState.FAILED
              || state == TransportLegState.CANCELLED;
      assertThat(TransportLegStateMachine.isTerminal(state)).isEqualTo(terminal);
      if (terminal) {
        for (TransportLegCommand nextCommand : TransportLegCommand.values()) {
          assertThat(TransportLegStateMachine.canTransition(state, nextCommand)).isFalse();
        }
      }
    }
  }
}
