package com.laundry.booking.internal.domain;

import com.laundry.shared.IllegalTransitionException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Pure state machine for a laundry request.
 *
 * <p>The plan lists the request vocabulary and the {@code QuotationAccepted} event but does not
 * draw the request diagram; the transition table below is the adopted interpretation recorded in
 * {@code docs/state-catalogue.md}. A provider accepts or declines a submitted request; an open
 * (submitted or accepted) request can be cancelled, expire, or - once a quotation is accepted - be
 * converted into an order.
 *
 * <p>The class has no Spring, database or clock dependency. It is a total function from (state,
 * command) to either the next state or {@link IllegalTransitionException}.
 */
public final class RequestStateMachine {

  private static final Map<RequestState, Map<RequestCommand, RequestState>> TRANSITIONS =
      buildTransitions();

  private RequestStateMachine() {}

  public static RequestState initialState() {
    return RequestState.SUBMITTED;
  }

  public static boolean canTransition(RequestState from, RequestCommand command) {
    return TRANSITIONS.get(from).containsKey(command);
  }

  /** Commands accepted in {@code from}; empty for a terminal state. */
  public static Set<RequestCommand> allowedCommands(RequestState from) {
    return TRANSITIONS.get(from).keySet();
  }

  public static boolean isTerminal(RequestState state) {
    return TRANSITIONS.get(state).isEmpty();
  }

  public static RequestState transition(RequestState from, RequestCommand command) {
    RequestState to = TRANSITIONS.get(from).get(command);
    if (to == null) {
      throw new IllegalTransitionException(
          "Request: " + command + " is not allowed in state " + from);
    }
    return to;
  }

  private static Map<RequestState, Map<RequestCommand, RequestState>> buildTransitions() {
    EnumMap<RequestState, Map<RequestCommand, RequestState>> transitions =
        new EnumMap<>(RequestState.class);
    transitions.put(
        RequestState.SUBMITTED,
        Map.of(
            RequestCommand.ACCEPT_REQUEST, RequestState.ACCEPTED,
            RequestCommand.DECLINE_REQUEST, RequestState.DECLINED,
            RequestCommand.CANCEL_REQUEST, RequestState.CANCELLED,
            RequestCommand.EXPIRE_REQUEST, RequestState.EXPIRED));
    transitions.put(
        RequestState.ACCEPTED,
        Map.of(
            RequestCommand.CONVERT, RequestState.CONVERTED,
            RequestCommand.CANCEL_REQUEST, RequestState.CANCELLED,
            RequestCommand.EXPIRE_REQUEST, RequestState.EXPIRED));
    transitions.put(RequestState.DECLINED, Map.of());
    transitions.put(RequestState.CANCELLED, Map.of());
    transitions.put(RequestState.EXPIRED, Map.of());
    transitions.put(RequestState.CONVERTED, Map.of());
    return Collections.unmodifiableMap(transitions);
  }
}
