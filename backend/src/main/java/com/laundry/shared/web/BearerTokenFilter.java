package com.laundry.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads {@code Authorization: Bearer <token>}, resolves it through {@link TokenAuthenticator} and
 * populates the Spring Security context with the stored token hash and role authorities.
 */
final class BearerTokenFilter extends OncePerRequestFilter {

  private static final String BEARER_PREFIX = "Bearer ";

  private final TokenAuthenticator authenticator;

  BearerTokenFilter(TokenAuthenticator authenticator) {
    this.authenticator = authenticator;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header != null
        && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())
        && SecurityContextHolder.getContext().getAuthentication() == null) {
      String rawToken = header.substring(BEARER_PREFIX.length()).trim();
      if (!rawToken.isEmpty()) {
        authenticator
            .authenticate(rawToken)
            .ifPresent(principal -> {
              List<SimpleGrantedAuthority> authorities =
                  principal.roles().stream()
                      .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                      .toList();
              UsernamePasswordAuthenticationToken authentication =
                  UsernamePasswordAuthenticationToken.authenticated(
                      principal.tokenHash(), null, authorities);
              SecurityContext context = SecurityContextHolder.createEmptyContext();
              context.setAuthentication(authentication);
              SecurityContextHolder.setContext(context);
            });
      }
    }
    filterChain.doFilter(request, response);
  }
}
