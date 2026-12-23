package com.laundry.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.booking.internal.domain.QuotationCommand;
import com.laundry.booking.internal.domain.QuotationState;
import com.laundry.booking.internal.domain.QuotationStateMachine;
import com.laundry.booking.internal.domain.RequestCommand;
import com.laundry.booking.internal.domain.RequestState;
import com.laundry.booking.internal.domain.RequestStateMachine;
import com.laundry.shared.IllegalTransitionException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;

/** Property-based tests for the request and quotation state machines. */
class BookingStateMachinesPropertyTest {

  private static final Set<QuotationState> QUOTATION_TERMINAL =
      EnumSet.of(QuotationState.ACCEPTED, QuotationState.REJECTED, QuotationState.SUPERSEDED);

  private static final Set<RequestState> REQUEST_TERMINAL =
      EnumSet.of(
          RequestState.DECLINED,
          RequestState.CANCELLED,
          RequestState.EXPIRED,
          RequestState.CONVERTED);

  @Property(tries = 10_000)
  void randomRequestSequencesNeverLeaveTheLegalStateSpace(
      @ForAll @Size(max = 40) List<RequestCommand> commands) {
    RequestState state = RequestStateMachine.initialState();

    for (RequestCommand command : commands) {
      RequestState current = state;
      if (RequestStateMachine.canTransition(current, command)) {
        RequestState next = RequestStateMachine.transition(current, command);
        if (next == RequestState.ACCEPTED) {
          assertThat(command).isEqualTo(RequestCommand.ACCEPT_REQUEST);
          assertThat(current).isEqualTo(RequestState.SUBMITTED);
        }
        if (next == RequestState.DECLINED) {
          assertThat(command).isEqualTo(RequestCommand.DECLINE_REQUEST);
          assertThat(current).isEqualTo(RequestState.SUBMITTED);
        }
        if (next == RequestState.CONVERTED) {
          assertThat(command).isEqualTo(RequestCommand.CONVERT);
          assertThat(current).isEqualTo(RequestState.ACCEPTED);
        }
        if (next == RequestState.CANCELLED) {
          assertThat(command).isEqualTo(RequestCommand.CANCEL_REQUEST);
          assertThat(current).isIn(RequestState.SUBMITTED, RequestState.ACCEPTED);
        }
        if (next == RequestState.EXPIRED) {
          assertThat(command).isEqualTo(RequestCommand.EXPIRE_REQUEST);
          assertThat(current).isIn(RequestState.SUBMITTED, RequestState.ACCEPTED);
        }
        state = next;
      } else {
        assertThatThrownBy(() -> RequestStateMachine.transition(current, command))
            .isInstanceOf(IllegalTransitionException.class);
      }

      assertThat(RequestStateMachine.isTerminal(state)).isEqualTo(REQUEST_TERMINAL.contains(state));
      if (REQUEST_TERMINAL.contains(state)) {
        for (RequestCommand nextCommand : RequestCommand.values()) {
          assertThat(RequestStateMachine.canTransition(state, nextCommand)).isFalse();
        }
      }
    }
  }

  @Property(tries = 10_000)
  void randomQuotationSequencesNeverLeaveTheLegalStateSpace(
      @ForAll @Size(max = 40) List<QuotationCommand> commands) {
    QuotationState state = QuotationStateMachine.initialState();

    for (QuotationCommand command : commands) {
      QuotationState current = state;
      if (QuotationStateMachine.canTransition(current, command)) {
        QuotationState next = QuotationStateMachine.transition(current, command);
        if (next == QuotationState.ACCEPTED) {
          assertThat(command).isEqualTo(QuotationCommand.ACCEPT);
          assertThat(current).isIn(QuotationState.SENT, QuotationState.CHANGE_REQUESTED);
        }
        if (next == QuotationState.REJECTED) {
          assertThat(command).isEqualTo(QuotationCommand.REJECT);
          assertThat(current).isIn(QuotationState.SENT, QuotationState.CHANGE_REQUESTED);
        }
        if (next == QuotationState.EXPIRED) {
          assertThat(command).isEqualTo(QuotationCommand.EXPIRE);
          assertThat(current).isIn(QuotationState.SENT, QuotationState.CHANGE_REQUESTED);
        }
        if (next == QuotationState.SUPERSEDED) {
          assertThat(command).isEqualTo(QuotationCommand.SUPERSEDE);
          assertThat(current)
              .isIn(QuotationState.SENT, QuotationState.CHANGE_REQUESTED, QuotationState.EXPIRED);
        }
        state = next;
      } else {
        assertThatThrownBy(() -> QuotationStateMachine.transition(current, command))
            .isInstanceOf(IllegalTransitionException.class);
      }

      // The expiry clock never pauses while the quotation is active.
      if (state == QuotationState.SENT || state == QuotationState.CHANGE_REQUESTED) {
        assertThat(QuotationStateMachine.canTransition(state, QuotationCommand.EXPIRE)).isTrue();
      }
      // An expired quotation waits for a reissue and nothing else.
      if (state == QuotationState.EXPIRED) {
        assertThat(QuotationStateMachine.allowedCommands(state))
            .containsExactly(QuotationCommand.SUPERSEDE);
      }
      // Accepted, rejected and superseded versions are terminal.
      assertThat(QuotationStateMachine.isTerminal(state))
          .isEqualTo(QUOTATION_TERMINAL.contains(state));
      if (QUOTATION_TERMINAL.contains(state)) {
        for (QuotationCommand nextCommand : QuotationCommand.values()) {
          assertThat(QuotationStateMachine.canTransition(state, nextCommand)).isFalse();
        }
      }
    }
  }
}
