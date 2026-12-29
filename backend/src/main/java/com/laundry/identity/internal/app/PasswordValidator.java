package com.laundry.identity.internal.app;

import java.util.regex.Pattern;

/**
 * Validator for password strength requirements.
 *
 * <p>Passwords must meet the following criteria:
 *
 * <ul>
 *   <li>Minimum 8 characters
 *   <li>At least one uppercase letter
 *   <li>At least one lowercase letter
 *   <li>At least one digit
 * </ul>
 */
public final class PasswordValidator {

  private static final int MIN_LENGTH = 8;
  private static final Pattern UPPERCASE = Pattern.compile("[A-Z]");
  private static final Pattern LOWERCASE = Pattern.compile("[a-z]");
  private static final Pattern DIGIT = Pattern.compile("[0-9]");

  private PasswordValidator() {}

  /**
   * Validate a password against strength requirements.
   *
   * @param password the password to validate
   * @return true if the password meets all requirements
   */
  public static boolean isValid(String password) {
    if (password == null || password.length() < MIN_LENGTH) {
      return false;
    }
    return UPPERCASE.matcher(password).find()
        && LOWERCASE.matcher(password).find()
        && DIGIT.matcher(password).find();
  }

  /**
   * Get a human-readable error message for password validation failure.
   *
   * @param password the password to validate
   * @return error message, or null if password is valid
   */
  public static String getErrorMessage(String password) {
    if (password == null) {
      return "Password is required";
    }
    if (password.length() < MIN_LENGTH) {
      return "Password must be at least " + MIN_LENGTH + " characters";
    }
    if (!UPPERCASE.matcher(password).find()) {
      return "Password must contain at least one uppercase letter";
    }
    if (!LOWERCASE.matcher(password).find()) {
      return "Password must contain at least one lowercase letter";
    }
    if (!DIGIT.matcher(password).find()) {
      return "Password must contain at least one digit";
    }
    return null;
  }
}
