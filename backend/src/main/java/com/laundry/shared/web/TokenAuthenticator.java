package com.laundry.shared.web;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Port implemented by the identity module so the security filter chain can resolve opaque Bearer
 * tokens without the shared kernel depending on identity.
 */
public interface TokenAuthenticator {

  /**
   * Resolve a raw Bearer token to its principal.
   *
   * @param rawToken the token sent by the client in {@code Authorization: Bearer <token>}
   * @return the principal when the token matches an active session, otherwise empty
   */
  Optional<TokenPrincipal> authenticate(String rawToken);

  /**
   * Authenticated token principal. {@code tokenHash} is the stored SHA-256 hash of the raw token.
   */
  record TokenPrincipal(
      String tokenHash, UUID userId, String email, String displayName, List<String> roles) {}
}
