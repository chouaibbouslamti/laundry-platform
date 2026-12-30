package com.laundry.provider.internal.web;

import com.laundry.shared.UnauthenticatedException;
import com.laundry.shared.web.TokenAuthenticator.TokenPrincipal;
import java.util.UUID;
import org.springframework.security.core.Authentication;

/** Small helpers to read the Bearer-token principal populated by the security filter chain. */
final class DashboardAuth {

  private DashboardAuth() {}

  static TokenPrincipal requirePrincipal(Authentication authentication) {
    if (authentication != null
        && authentication.getPrincipal() instanceof TokenPrincipal principal) {
      return principal;
    }
    throw new UnauthenticatedException("Authentication required");
  }

  static UUID viewerId(Authentication authentication) {
    if (authentication != null
        && authentication.getPrincipal() instanceof TokenPrincipal principal) {
      return principal.userId();
    }
    return null;
  }
}
