package com.laundry.shared;

/**
 * Thrown when an operation needs a signed-in actor but the request has no valid session.
 *
 * <p>The web layer maps it to HTTP 401 with a stable {@code UNAUTHENTICATED} problem code. Modules
 * throw this through the identity API instead of depending on Spring Security types.
 */
public final class UnauthenticatedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public UnauthenticatedException(String message) {
    super(message);
  }
}
