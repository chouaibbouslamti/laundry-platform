package com.laundry.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.booking.internal.domain.QuotationCommand;
import com.laundry.booking.internal.domain.QuotationState;
import com.laundry.booking.internal.domain.QuotationStateMachine;
import com.laundry.shared.IllegalTransitionException;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Example tests for the quotation machine, including the expiry-clock and reissue rules. */
class QuotationStateMachineTest {

  @Test
  void initialQuotationIsSent() {
    assertThat(QuotationStateMachine.initialState()).isEqualTo(QuotationState.SENT);
  }

  @Test
  void customerCanAcceptASentQuotation() {
    assertThat(QuotationStateMachine.transition(QuotationState.SENT, QuotationCommand.ACCEPT))
        .isEqualTo(QuotationState.ACCEPTED);
    assertThat(QuotationStateMachine.isTerminal(QuotationState.ACCEPTED)).isTrue();
  }

  @Test
  void askingForAChangeDoesNotPauseTheExpiryClock() {
    assertThat(
            QuotationStateMachine.transition(QuotationState.SENT, QuotationCommand.REQUEST_CHANGE))
        .isEqualTo(QuotationState.CHANGE_REQUESTED);

    assertThat(QuotationStateMachine.canTransition(QuotationState.SENT, QuotationCommand.EXPIRE))
        .isTrue();
    assertThat(
            QuotationStateMachine.canTransition(
                QuotationState.CHANGE_REQUESTED, QuotationCommand.EXPIRE))
        .isTrue();
    assertThat(
            QuotationStateMachine.transition(
                QuotationState.CHANGE_REQUESTED, QuotationCommand.EXPIRE))
        .isEqualTo(QuotationState.EXPIRED);
  }

  @Test
  void changeCanBeAcceptedRejectedOrSupersededButNotRequestedTwice() {
    assertThat(
            QuotationStateMachine.transition(
                QuotationState.CHANGE_REQUESTED, QuotationCommand.ACCEPT))
        .isEqualTo(QuotationState.ACCEPTED);
    assertThat(
            QuotationStateMachine.transition(
                QuotationState.CHANGE_REQUESTED, QuotationCommand.REJECT))
        .isEqualTo(QuotationState.REJECTED);
    assertThat(
            QuotationStateMachine.transition(
                QuotationState.CHANGE_REQUESTED, QuotationCommand.SUPERSEDE))
        .isEqualTo(QuotationState.SUPERSEDED);
    assertThatThrownBy(() ->
            QuotationStateMachine.transition(
                QuotationState.CHANGE_REQUESTED, QuotationCommand.REQUEST_CHANGE))
        .isInstanceOf(IllegalTransitionException.class);
  }

  @Test
  void expiredQuotationCanOnlyBeSupersededByANewVersion() {
    assertThat(QuotationStateMachine.isTerminal(QuotationState.EXPIRED)).isFalse();
    assertThat(QuotationStateMachine.allowedCommands(QuotationState.EXPIRED))
        .isEqualTo(Set.of(QuotationCommand.SUPERSEDE));
    assertThat(QuotationStateMachine.transition(QuotationState.EXPIRED, QuotationCommand.SUPERSEDE))
        .isEqualTo(QuotationState.SUPERSEDED);

    for (QuotationCommand command :
        new QuotationCommand[] {
          QuotationCommand.ACCEPT,
          QuotationCommand.REJECT,
          QuotationCommand.REQUEST_CHANGE,
          QuotationCommand.EXPIRE
        }) {
      assertThatThrownBy(() -> QuotationStateMachine.transition(QuotationState.EXPIRED, command))
          .isInstanceOf(IllegalTransitionException.class);
    }
  }

  @Test
  void terminalQuotationsRejectEveryCommand() {
    for (QuotationState terminal :
        new QuotationState[] {
          QuotationState.ACCEPTED, QuotationState.REJECTED, QuotationState.SUPERSEDED
        }) {
      assertThat(QuotationStateMachine.isTerminal(terminal)).isTrue();
      assertThat(QuotationStateMachine.allowedCommands(terminal)).isEmpty();
      for (QuotationCommand command : QuotationCommand.values()) {
        assertThatThrownBy(() -> QuotationStateMachine.transition(terminal, command))
            .isInstanceOf(IllegalTransitionException.class);
      }
    }
  }
}
