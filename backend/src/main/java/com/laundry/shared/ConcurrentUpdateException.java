package com.laundry.shared;

/**
 * Thrown when an optimistic update loses a race: the row was changed or removed after it was read
 * with the {@code version} column the caller still holds.
 *
 * <p>Callers should reload the aggregate and retry the command; the pure state machine decides
 * whether it is still legal on the fresh state.
 */
public final class ConcurrentUpdateException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ConcurrentUpdateException(String message) {
    super(message);
  }
}
