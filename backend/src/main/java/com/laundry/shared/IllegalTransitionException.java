package com.laundry.shared;

/**
 * Thrown by a pure state machine when a command cannot be applied to the current state.
 *
 * <p>Two situations raise it: the state has no transition for that command, or a side flag (for
 * example an order {@code hold}) blocks every command. It is a domain/programming error raised
 * before any persistence, so the web layer can later map it to an HTTP 409 Conflict problem
 * response.
 */
public final class IllegalTransitionException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public IllegalTransitionException(String message) {
    super(message);
  }
}
