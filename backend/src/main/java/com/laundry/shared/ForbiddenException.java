package com.laundry.shared;

/**
 * Thrown when a signed-in actor is not allowed to perform an operation or touch a resource.
 *
 * <p>Ownership checks throw this when the authenticated user is not the owner, and role checks
 * throw it when none of the required roles is held. The web layer maps it to HTTP 403 with a stable
 * {@code FORBIDDEN} problem code.
 */
public final class ForbiddenException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ForbiddenException(String message) {
    super(message);
  }
}
