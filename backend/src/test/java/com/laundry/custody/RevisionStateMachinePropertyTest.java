package com.laundry.custody;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.custody.internal.domain.RevisionCommand;
import com.laundry.custody.internal.domain.RevisionState;
import com.laundry.custody.internal.domain.RevisionStateMachine;
import com.laundry.shared.IllegalTransitionException;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;

/**
 * Property-based tests for the inventory revision machine: dual confirmation, exactly one lock, and
 * immutability of a locked revision.
 */
class RevisionStateMachinePropertyTest {

  @Property(tries = 10_000)
  void aRevisionLocksAtMostOnceAndOnlyAfterBothPartiesConfirm(
      @ForAll @Size(max = 40) List<RevisionCommand> commands) {
    RevisionState state = RevisionStateMachine.initialState();
    int customerConfirmations = 0;
    int providerConfirmations = 0;
    int locks = 0;

    for (RevisionCommand command : commands) {
      RevisionState current = state;
      if (RevisionStateMachine.canTransition(current, command)) {
        RevisionState next = RevisionStateMachine.transition(current, command);
        if (command == RevisionCommand.CONFIRM_CUSTOMER) {
          customerConfirmations++;
        }
        if (command == RevisionCommand.CONFIRM_PROVIDER) {
          providerConfirmations++;
        }
        if (next == RevisionState.LOCKED) {
          locks++;
          assertThat(current)
              .isIn(RevisionState.CONFIRMED_BY_CUSTOMER, RevisionState.CONFIRMED_BY_PROVIDER);
          assertThat(command)
              .isIn(RevisionCommand.CONFIRM_CUSTOMER, RevisionCommand.CONFIRM_PROVIDER);
        }
        state = next;
      } else {
        assertThatThrownBy(() -> RevisionStateMachine.transition(current, command))
            .isInstanceOf(IllegalTransitionException.class);
      }

      assertThat(customerConfirmations).isBetween(0, 1);
      assertThat(providerConfirmations).isBetween(0, 1);
      assertThat(locks).isLessThanOrEqualTo(1);
      assertThat(state).isNotNull();
      switch (state) {
        case OPEN -> {
          assertThat(customerConfirmations).isZero();
          assertThat(providerConfirmations).isZero();
          assertThat(locks).isZero();
        }
        case CONFIRMED_BY_CUSTOMER -> {
          assertThat(customerConfirmations).isEqualTo(1);
          assertThat(providerConfirmations).isZero();
          assertThat(locks).isZero();
        }
        case CONFIRMED_BY_PROVIDER -> {
          assertThat(customerConfirmations).isZero();
          assertThat(providerConfirmations).isEqualTo(1);
          assertThat(locks).isZero();
        }
        case LOCKED -> {
          assertThat(customerConfirmations).isEqualTo(1);
          assertThat(providerConfirmations).isEqualTo(1);
          assertThat(locks).isEqualTo(1);
        }
        case SUPERSEDED -> {
          assertThat(customerConfirmations + providerConfirmations).isLessThanOrEqualTo(1);
          assertThat(locks).isZero();
        }
      }
      assertThat(RevisionStateMachine.isTerminal(state))
          .isEqualTo(state == RevisionState.LOCKED || state == RevisionState.SUPERSEDED);
      if (RevisionStateMachine.isTerminal(state)) {
        for (RevisionCommand nextCommand : RevisionCommand.values()) {
          assertThat(RevisionStateMachine.canTransition(state, nextCommand)).isFalse();
        }
      }
    }
  }
}
