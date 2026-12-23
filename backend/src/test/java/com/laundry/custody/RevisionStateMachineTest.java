package com.laundry.custody;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.custody.internal.domain.RevisionCommand;
import com.laundry.custody.internal.domain.RevisionState;
import com.laundry.custody.internal.domain.RevisionStateMachine;
import com.laundry.shared.IllegalTransitionException;
import org.junit.jupiter.api.Test;

/** Example tests for dual confirmation and locking of an inventory revision. */
class RevisionStateMachineTest {

  @Test
  void aNewRevisionStartsOpen() {
    assertThat(RevisionStateMachine.initialState()).isEqualTo(RevisionState.OPEN);
    assertThat(RevisionStateMachine.isTerminal(RevisionState.OPEN)).isFalse();
  }

  @Test
  void customerConfirmingFirstLocksOnProvidersConfirmation() {
    RevisionState afterCustomer =
        RevisionStateMachine.transition(RevisionState.OPEN, RevisionCommand.CONFIRM_CUSTOMER);
    assertThat(afterCustomer).isEqualTo(RevisionState.CONFIRMED_BY_CUSTOMER);
    assertThat(RevisionStateMachine.isTerminal(afterCustomer)).isFalse();

    RevisionState locked =
        RevisionStateMachine.transition(afterCustomer, RevisionCommand.CONFIRM_PROVIDER);
    assertThat(locked).isEqualTo(RevisionState.LOCKED);
    assertThat(RevisionStateMachine.isTerminal(locked)).isTrue();
  }

  @Test
  void providerConfirmingFirstLocksOnCustomersConfirmation() {
    RevisionState afterProvider =
        RevisionStateMachine.transition(RevisionState.OPEN, RevisionCommand.CONFIRM_PROVIDER);
    assertThat(afterProvider).isEqualTo(RevisionState.CONFIRMED_BY_PROVIDER);

    RevisionState locked =
        RevisionStateMachine.transition(afterProvider, RevisionCommand.CONFIRM_CUSTOMER);
    assertThat(locked).isEqualTo(RevisionState.LOCKED);
  }

  @Test
  void theSamePartyCannotConfirmTwice() {
    assertThatThrownBy(() ->
            RevisionStateMachine.transition(
                RevisionState.CONFIRMED_BY_CUSTOMER, RevisionCommand.CONFIRM_CUSTOMER))
        .isInstanceOf(IllegalTransitionException.class);
    assertThatThrownBy(() ->
            RevisionStateMachine.transition(
                RevisionState.CONFIRMED_BY_PROVIDER, RevisionCommand.CONFIRM_PROVIDER))
        .isInstanceOf(IllegalTransitionException.class);
  }

  @Test
  void aNewRevisionSupersedesOneThatIsNotLockedYet() {
    for (RevisionState open :
        new RevisionState[] {
          RevisionState.OPEN,
          RevisionState.CONFIRMED_BY_CUSTOMER,
          RevisionState.CONFIRMED_BY_PROVIDER
        }) {
      assertThat(RevisionStateMachine.transition(open, RevisionCommand.SUPERSEDE))
          .isEqualTo(RevisionState.SUPERSEDED);
    }
  }

  @Test
  void lockedRevisionNeverChangesAgain() {
    RevisionState locked =
        RevisionStateMachine.transition(
            RevisionStateMachine.transition(RevisionState.OPEN, RevisionCommand.CONFIRM_CUSTOMER),
            RevisionCommand.CONFIRM_PROVIDER);
    assertThat(locked).isEqualTo(RevisionState.LOCKED);
    assertThat(RevisionStateMachine.allowedCommands(locked)).isEmpty();

    assertThatThrownBy(() -> RevisionStateMachine.transition(locked, RevisionCommand.SUPERSEDE))
        .isInstanceOf(IllegalTransitionException.class);
    for (RevisionCommand command : RevisionCommand.values()) {
      assertThatThrownBy(() -> RevisionStateMachine.transition(locked, command))
          .isInstanceOf(IllegalTransitionException.class);
    }
  }

  @Test
  void supersededRevisionRejectsEveryCommand() {
    RevisionState superseded = RevisionState.SUPERSEDED;
    assertThat(RevisionStateMachine.isTerminal(superseded)).isTrue();
    assertThat(RevisionStateMachine.allowedCommands(superseded)).isEmpty();
    for (RevisionCommand command : RevisionCommand.values()) {
      assertThatThrownBy(() -> RevisionStateMachine.transition(superseded, command))
          .isInstanceOf(IllegalTransitionException.class);
    }
  }
}
