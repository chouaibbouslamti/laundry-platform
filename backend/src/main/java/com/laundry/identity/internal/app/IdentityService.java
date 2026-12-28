package com.laundry.identity.internal.app;

import com.laundry.identity.internal.persistence.UserRecord;
import com.laundry.identity.internal.persistence.UserRepository;
import com.laundry.shared.ForbiddenException;
import com.laundry.shared.UnauthenticatedException;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Identity service implementing the public contract (Step 6): - currentActor(): returns the
 * logged-in user or throws UnauthenticatedException - requireRole(role): throws ForbiddenException
 * if the user lacks the role - Session management: read/write session token_hash on the user row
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
    Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    if (principal == null || !(principal instanceof String token) || token.isEmpty()) {
      throw new UnauthenticatedException("No authenticated actor");
    }
    return users
        .findByTokenHash(token)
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

  /** Writes a token hash into the actor's session row; called once after login. */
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
