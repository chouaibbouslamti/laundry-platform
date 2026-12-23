package com.laundry.booking.internal.domain;

import com.laundry.shared.IllegalTransitionException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Pure state machine for one version of a quotation.
 *
 * <p>Rules from the plan that shape the table:
 *
 * <ul>
 *   <li>Asking a question or requesting a change moves the quote to {@code CHANGE_REQUESTED} but
 *       does not stop the expiry clock, so {@code EXPIRE} is allowed from both active states.
 *   <li>A new version supersedes the old one from {@code SENT} or {@code CHANGE_REQUESTED}.
 *   <li>An expired quote can be reissued as a new version while the request is open, so {@code
 *       SUPERSEDE} is also allowed from {@code EXPIRED}.
 *   <li>{@code ACCEPTED}, {@code REJECTED} and {@code SUPERSEDED} are terminal.
 * </ul>
 *
 * <p>Whether the request is still open and whether one {@code SENT} quotation per request already
 * exists are application/transaction and database concerns, not state-machine rules.
 */
public final class QuotationStateMachine {

  private static final Map<QuotationState, Map<QuotationCommand, QuotationState>> TRANSITIONS =
      buildTransitions();

  private QuotationStateMachine() {}

  public static QuotationState initialState() {
    return QuotationState.SENT;
  }

  public static boolean canTransition(QuotationState from, QuotationCommand command) {
    return TRANSITIONS.get(from).containsKey(command);
  }

  /** Commands accepted in {@code from}; empty for a terminal state. */
  public static Set<QuotationCommand> allowedCommands(QuotationState from) {
    return TRANSITIONS.get(from).keySet();
  }

  public static boolean isTerminal(QuotationState state) {
    return TRANSITIONS.get(state).isEmpty();
  }

  public static QuotationState transition(QuotationState from, QuotationCommand command) {
    QuotationState to = TRANSITIONS.get(from).get(command);
    if (to == null) {
      throw new IllegalTransitionException(
          "Quotation: " + command + " is not allowed in state " + from);
    }
    return to;
  }

  private static Map<QuotationState, Map<QuotationCommand, QuotationState>> buildTransitions() {
    EnumMap<QuotationState, Map<QuotationCommand, QuotationState>> transitions =
        new EnumMap<>(QuotationState.class);
    transitions.put(
        QuotationState.SENT,
        Map.of(
            QuotationCommand.ACCEPT, QuotationState.ACCEPTED,
            QuotationCommand.REJECT, QuotationState.REJECTED,
            QuotationCommand.REQUEST_CHANGE, QuotationState.CHANGE_REQUESTED,
            QuotationCommand.EXPIRE, QuotationState.EXPIRED,
            QuotationCommand.SUPERSEDE, QuotationState.SUPERSEDED));
    transitions.put(
        QuotationState.CHANGE_REQUESTED,
        Map.of(
            QuotationCommand.ACCEPT, QuotationState.ACCEPTED,
            QuotationCommand.REJECT, QuotationState.REJECTED,
            QuotationCommand.EXPIRE, QuotationState.EXPIRED,
            QuotationCommand.SUPERSEDE, QuotationState.SUPERSEDED));
    transitions.put(
        QuotationState.EXPIRED, Map.of(QuotationCommand.SUPERSEDE, QuotationState.SUPERSEDED));
    transitions.put(QuotationState.SUPERSEDED, Map.of());
    transitions.put(QuotationState.REJECTED, Map.of());
    transitions.put(QuotationState.ACCEPTED, Map.of());
    return Collections.unmodifiableMap(transitions);
  }
}
