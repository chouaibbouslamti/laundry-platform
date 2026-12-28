package com.laundry.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Immutable exact monetary amount with its currency.
 *
 * <p>Money is stored as {@link BigDecimal}, never as {@code double}, because binary floating point
 * cannot represent values such as {@code 0.10} exactly. The scale is always two decimal places and
 * the magnitude is limited to {@code 9,999,999,999.99}, matching the {@code numeric(12,2)} columns
 * in PostgreSQL.
 *
 * <p>Operations are safe by construction:
 *
 * <ul>
 *   <li>an amount with more than two decimal places is rejected instead of silently rounded;
 *   <li>adding, subtracting or comparing two different currencies throws {@link
 *       IllegalArgumentException} — there is no implicit conversion;
 *   <li>{@link #times(BigDecimal)} rounds the exact product to cents with {@link
 *       RoundingMode#HALF_UP} (commercial rounding, the same rule the commission policy documents).
 * </ul>
 */
public record Money(BigDecimal amount, CurrencyCode currency) implements Comparable<Money> {

  private static final int SCALE = 2;
  private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");

  /** Normalises the scale to two decimals and rejects values that would not fit the database. */
  public Money {
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(currency, "currency");
    try {
      amount = amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException tooPrecise) {
      throw new IllegalArgumentException(
          "Money has at most two decimal places, got: " + amount.toPlainString(), tooPrecise);
    }
    if (amount.abs().compareTo(MAX_AMOUNT) > 0) {
      throw new IllegalArgumentException(
          "Money must be between -" + MAX_AMOUNT + " and " + MAX_AMOUNT + ", got: " + amount);
    }
  }

  /** Zero in the given currency. */
  public static Money zero(CurrencyCode currency) {
    return new Money(BigDecimal.ZERO, currency);
  }

  /** Parses a decimal string, for example {@code Money.of("150.00", CurrencyCode.MAD)}. */
  public static Money of(String amount, CurrencyCode currency) {
    Objects.requireNonNull(amount, "amount");
    return new Money(new BigDecimal(amount), currency);
  }

  /** Exact sum; both operands must share the currency. */
  public Money plus(Money other) {
    return new Money(amount.add(requireSameCurrency(other).amount), currency);
  }

  /** Exact difference; both operands must share the currency. */
  public Money minus(Money other) {
    return new Money(amount.subtract(requireSameCurrency(other).amount), currency);
  }

  /**
   * Multiplies by an exact decimal factor (for example a commission rate) and rounds the result to
   * cents with {@link RoundingMode#HALF_UP}: a third decimal of 5 or more rounds away from zero.
   */
  public Money times(BigDecimal factor) {
    Objects.requireNonNull(factor, "factor");
    BigDecimal rounded = amount.multiply(factor).setScale(SCALE, RoundingMode.HALF_UP);
    return new Money(rounded, currency);
  }

  /** The same amount with the opposite sign. */
  public Money negated() {
    return new Money(amount.negate(), currency);
  }

  public boolean isZero() {
    return amount.signum() == 0;
  }

  public boolean isPositive() {
    return amount.signum() > 0;
  }

  public boolean isNegative() {
    return amount.signum() < 0;
  }

  @Override
  public int compareTo(Money other) {
    return amount.compareTo(requireSameCurrency(other).amount);
  }

  @Override
  public String toString() {
    return amount.toPlainString() + " " + currency;
  }

  private Money requireSameCurrency(Money other) {
    Objects.requireNonNull(other, "other");
    if (!currency.equals(other.currency)) {
      throw new IllegalArgumentException(
          "Cannot combine " + currency + " and " + other.currency + " without a conversion rate");
    }
    return other;
  }
}
