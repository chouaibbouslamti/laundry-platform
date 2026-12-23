package com.laundry.custody.internal.domain;

import com.laundry.shared.IllegalTransitionException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Pure state machine for dual confirmation of one inventory revision.
 *
 * <p>Rules from the plan that shape the table:
 *
 * <ul>
 *   <li>Either party can confirm first: {@code OPEN} moves to {@code CONFIRMED_BY_CUSTOMER} or
 *       {@code CONFIRMED_BY_PROVIDER}.
 *   <li>The first party cannot confirm twice; only the other party's confirmation is accepted.
 *   <li>The second, distinct confirmation locks the revision in the same transaction: the only way
 *       into {@code LOCKED}.
 *   <li>{@code LOCKED} is terminal: no confirmation and no supersede can change a locked revision.
 *       {@code SUPERSEDED} is terminal too.
 *   <li>A newer revision can replace an open or half-confirmed one, which restarts confirmation;
 *       the replacement is a separate {@code OPEN} revision instance.
 * </ul>
 *
 * <p>Whether the row is locked in the database, that only one revision per order awaits
 * confirmation, and that confirmations are transactional are persistence concerns for a later step,
 * not rules of this pure machine.
 */
public final class RevisionStateMachine {

  private static final Map<RevisionState, Map<RevisionCommand, RevisionState>> TRANSITIONS =
      buildTransitions();

  private RevisionStateMachine() {}

  public static RevisionState initialState() {
    return RevisionState.OPEN;
  }

  public static boolean canTransition(RevisionState from, RevisionCommand command) {
    return TRANSITIONS.get(from).containsKey(command);
  }

  /** Commands accepted in {@code from}; empty for a terminal state. */
  public static Set<RevisionCommand> allowedCommands(RevisionState from) {
    return TRANSITIONS.get(from).keySet();
  }

  public static boolean isTerminal(RevisionState state) {
    return TRANSITIONS.get(state).isEmpty();
  }

  public static RevisionState transition(RevisionState from, RevisionCommand command) {
    RevisionState to = TRANSITIONS.get(from).get(command);
    if (to == null) {
      throw new IllegalTransitionException(
          "Inventory revision: " + command + " is not allowed in state " + from);
    }
    return to;
  }

  private static Map<RevisionState, Map<RevisionCommand, RevisionState>> buildTransitions() {
    EnumMap<RevisionState, Map<RevisionCommand, RevisionState>> transitions =
        new EnumMap<>(RevisionState.class);
    transitions.put(
        RevisionState.OPEN,
        Map.of(
            RevisionCommand.CONFIRM_CUSTOMER, RevisionState.CONFIRMED_BY_CUSTOMER,
            RevisionCommand.CONFIRM_PROVIDER, RevisionState.CONFIRMED_BY_PROVIDER,
            RevisionCommand.SUPERSEDE, RevisionState.SUPERSEDED));
    transitions.put(
        RevisionState.CONFIRMED_BY_CUSTOMER,
        Map.of(
            RevisionCommand.CONFIRM_PROVIDER, RevisionState.LOCKED,
            RevisionCommand.SUPERSEDE, RevisionState.SUPERSEDED));
    transitions.put(
        RevisionState.CONFIRMED_BY_PROVIDER,
        Map.of(
            RevisionCommand.CONFIRM_CUSTOMER, RevisionState.LOCKED,
            RevisionCommand.SUPERSEDE, RevisionState.SUPERSEDED));
    transitions.put(RevisionState.LOCKED, Map.of());
    transitions.put(RevisionState.SUPERSEDED, Map.of());
    return Collections.unmodifiableMap(transitions);
  }
}
