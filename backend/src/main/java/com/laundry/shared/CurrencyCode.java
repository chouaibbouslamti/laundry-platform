package com.laundry.shared;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * ISO 4217 alphabetic currency code: exactly three uppercase letters, for example {@code MAD}.
 *
 * <p>Every {@link Money} carries its currency so amounts in different currencies can never be added
 * or compared by accident. This type does not convert currencies; conversion would be a separate
 * service with explicit exchange rates. The rule matches the database check {@code ^[A-Z]{3}$} used
 * on every money column.
 */
public record CurrencyCode(String value) {

  private static final Pattern THREE_UPPERCASE_LETTERS = Pattern.compile("[A-Z]{3}");

  /** Moroccan dirham, the launch currency. */
  public static final CurrencyCode MAD = new CurrencyCode("MAD");

  /** Euro, accepted by the type and the database check. */
  public static final CurrencyCode EUR = new CurrencyCode("EUR");

  /** US dollar, accepted by the type and the database check. */
  public static final CurrencyCode USD = new CurrencyCode("USD");

  /** Rejects anything that is not three uppercase ASCII letters. */
  public CurrencyCode {
    Objects.requireNonNull(value, "value");
    if (!THREE_UPPERCASE_LETTERS.matcher(value).matches()) {
      throw new IllegalArgumentException(
          "Currency code must be three uppercase letters, got: " + value);
    }
  }

  /** Parses a three-letter code, for example {@code CurrencyCode.of("MAD")}. */
  public static CurrencyCode of(String value) {
    return new CurrencyCode(value);
  }

  @Override
  public String toString() {
    return value;
  }
}
