package com.laundry.identity.internal.app;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password encoder using BCrypt for secure password hashing.
 *
 * <p>BCrypt is the default password encoder in Spring Security and provides automatic salting and
 * adaptive hashing. The default strength factor (10) provides a good balance between security and
 * performance.
 */
public final class LaundryPasswordEncoder {

  private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder();

  private LaundryPasswordEncoder() {}

  /** Hash a raw password for storage. */
  public static String encode(String rawPassword) {
    return ENCODER.encode(rawPassword);
  }

  /** Verify a raw password against a stored hash. */
  public static boolean matches(String rawPassword, String encodedPassword) {
    return ENCODER.matches(rawPassword, encodedPassword);
  }
}
