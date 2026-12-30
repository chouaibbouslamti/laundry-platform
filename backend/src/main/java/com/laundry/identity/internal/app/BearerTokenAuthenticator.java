package com.laundry.identity.internal.app;

import com.laundry.identity.internal.persistence.UserRecord;
import com.laundry.identity.internal.persistence.UserRepository;
import com.laundry.shared.web.TokenAuthenticator;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Resolves raw Bearer tokens against the hashed token stored on active users. */
@Component
public class BearerTokenAuthenticator implements TokenAuthenticator {

  private final UserRepository users;

  public BearerTokenAuthenticator(UserRepository users) {
    this.users = users;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<TokenPrincipal> authenticate(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      return Optional.empty();
    }
    String tokenHash = TokenHasher.hash(rawToken);
    return users
        .findByTokenHash(tokenHash)
        .filter(UserRecord::isActive)
        .map(user ->
            new TokenPrincipal(
                tokenHash, user.id(), user.email(), user.displayName(), user.roles()));
  }
}
