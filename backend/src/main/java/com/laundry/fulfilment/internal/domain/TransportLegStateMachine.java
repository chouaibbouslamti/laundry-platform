package com.laundry.fulfilment.internal.domain;

import com.laundry.shared.IllegalTransitionException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Pure state machine for one transport leg.
 *
 * <p>The plan fixes the vocabulary ({@code PLANNED}, {@code SCHEDULED}, {@code EN_ROUTE}, {@code
 * ARRIVED}, {@code DONE}, {@code FAILED}, {@code CANCELLED}) but does not draw its edges. The
 * adopted table, recorded in {@code docs/state-catalogue.md}, is the happy path {@code PLANNED ->
 * SCHEDULED -> EN_ROUTE -> ARRIVED -> DONE}, with {@code FAIL} allowed from {@code SCHEDULED},
 * {@code EN_ROUTE} and {@code ARRIVED}, and {@code CANCEL} allowed only before departure.
 */
public final class TransportLegStateMachine {

  private static final Map<TransportLegState, Map<TransportLegCommand, TransportLegState>>
      TRANSITIONS = buildTransitions();

  private TransportLegStateMachine() {}

  public static TransportLegState initialState() {
    return TransportLegState.PLANNED;
  }

  public static boolean canTransition(TransportLegState from, TransportLegCommand command) {
    return TRANSITIONS.get(from).containsKey(command);
  }

  /** Commands accepted in {@code from}; empty for a terminal state. */
  public static Set<TransportLegCommand> allowedCommands(TransportLegState from) {
    return TRANSITIONS.get(from).keySet();
  }

  public static boolean isTerminal(TransportLegState state) {
    return TRANSITIONS.get(state).isEmpty();
  }

  public static TransportLegState transition(TransportLegState from, TransportLegCommand command) {
    TransportLegState to = TRANSITIONS.get(from).get(command);
    if (to == null) {
      throw new IllegalTransitionException(
          "Transport leg: " + command + " is not allowed in state " + from);
    }
    return to;
  }

  private static Map<TransportLegState, Map<TransportLegCommand, TransportLegState>>
      buildTransitions() {
    EnumMap<TransportLegState, Map<TransportLegCommand, TransportLegState>> transitions =
        new EnumMap<>(TransportLegState.class);
    transitions.put(
        TransportLegState.PLANNED,
        Map.of(
            TransportLegCommand.SCHEDULE, TransportLegState.SCHEDULED,
            TransportLegCommand.CANCEL, TransportLegState.CANCELLED));
    transitions.put(
        TransportLegState.SCHEDULED,
        Map.of(
            TransportLegCommand.START, TransportLegState.EN_ROUTE,
            TransportLegCommand.FAIL, TransportLegState.FAILED,
            TransportLegCommand.CANCEL, TransportLegState.CANCELLED));
    transitions.put(
        TransportLegState.EN_ROUTE,
        Map.of(
            TransportLegCommand.ARRIVE, TransportLegState.ARRIVED,
            TransportLegCommand.FAIL, TransportLegState.FAILED));
    transitions.put(
        TransportLegState.ARRIVED,
        Map.of(
            TransportLegCommand.COMPLETE, TransportLegState.DONE,
            TransportLegCommand.FAIL, TransportLegState.FAILED));
    transitions.put(TransportLegState.DONE, Map.of());
    transitions.put(TransportLegState.FAILED, Map.of());
    transitions.put(TransportLegState.CANCELLED, Map.of());
    return Collections.unmodifiableMap(transitions);
  }
}
