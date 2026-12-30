package com.laundry.identity.internal.app;

import com.laundry.identity.internal.persistence.UserRecord;
import com.laundry.identity.internal.persistence.UserRepository;
import com.laundry.shared.ForbiddenException;
import com.laundry.shared.UnauthenticatedException;
import com.laundry.shared.web.TokenAuthenticator.TokenPrincipal;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Identity service implementing the public contract (Step 6): - currentActor(): returns the
 * logged-in user or throws UnauthenticatedException - requireRole(role): throws ForbiddenException
 * if the user lacks the role - Session management: read/write the hashed session token on the user
 * row
 *
 * <p>All methods are transactional so the actor cannot change mid-request.
 */
@Service
public class IdentityService {

  private final UserRepository users;

  public IdentityService(UserRepository users) {
    this.users = users;
  }

  /** Returns the authenticated user, or throws if none is signed in. */
  @Transactional(readOnly = true)
  public UserRecord currentActor() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    String tokenHash = null;
    if (authentication != null) {
      if (authentication.getPrincipal() instanceof TokenPrincipal principal) {
        tokenHash = principal.tokenHash();
      } else if (authentication.getPrincipal() instanceof String value) {
        tokenHash = value;
      }
    }
    if (tokenHash == null || tokenHash.isEmpty()) {
      throw new UnauthenticatedException("No authenticated actor");
    }
    return users
        .findByTokenHash(tokenHash)
        .filter(UserRecord::isActive)
        .orElseThrow(() -> new UnauthenticatedException("Unknown actor token"));
  }

  /** Returns true if the actor holds the given role, otherwise ForbiddenException. */
  @Transactional
  public boolean requireRole(String role) {
    UserRecord actor = currentActor();
    if (!actor.roles().contains(role)) {
      throw new ForbiddenException("Actor " + actor.id() + " does not have role [" + role + "]");
    }
    return true;
  }

  /** Writes a hashed token into the actor's session row; called once after login. */
  @Transactional
  public void setSessionToken(UUID userId, String tokenHash) {
    users.updateTokenHashDirectly(userId, tokenHash);
  }

  /** Clears the session token (logout). */
  @Transactional
  public void clearSessionToken(UUID userId) {
    users.updateTokenHashDirectly(userId, null);
  }
}
