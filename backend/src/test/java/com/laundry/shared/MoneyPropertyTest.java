package com.laundry.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property-based tests for exact money arithmetic.
 *
 * <p>Amounts are generated as whole cents so every generated {@link Money} is valid. The invariants
 * checked here (exact addition, and rounding to the nearest cent with HALF_UP) are the arithmetic
 * foundation the ledger property test builds on.
 */
class MoneyPropertyTest {

  @Property(tries = 1_000)
  void additionIsCommutativeAndUndoneBySubtraction(
      @ForAll("madAmounts") Money a, @ForAll("madAmounts") Money b) {
    assertThat(a.plus(b)).isEqualTo(b.plus(a));
    assertThat(a.plus(b).minus(b)).isEqualTo(a);
    assertThat(a.plus(b).minus(a)).isEqualTo(b);
  }

  @Property(tries = 1_000)
  void linearCombinationsMatchIndependentDecimalMath(
      @ForAll("madAmounts") Money a, @ForAll("madAmounts") Money b, @ForAll("madAmounts") Money c) {
    Money actual = a.plus(b).minus(c);
    BigDecimal expected = a.amount().add(b.amount()).subtract(c.amount());

    assertThat(actual.amount()).isEqualByComparingTo(expected);
    assertThat(actual.amount().scale()).isEqualTo(2);
    assertThat(actual.currency()).isEqualTo(CurrencyCode.MAD);
  }

  @Property(tries = 1_000)
  void timesRoundsToTheNearestCentWithHalfUp(
      @ForAll("madAmounts") Money amount, @ForAll("rates") BigDecimal rate) {
    Money rounded = amount.times(rate);
    BigDecimal exact = amount.amount().multiply(rate);

    assertThat(rounded.amount().scale()).isEqualTo(2);
    assertThat(rounded.amount().subtract(exact).abs()).isLessThanOrEqualTo(new BigDecimal("0.005"));

    // When the exact product sits exactly on a half cent, HALF_UP moves away from zero.
    BigDecimal remainder = exact.abs().remainder(new BigDecimal("0.01"));
    if (remainder.compareTo(new BigDecimal("0.005")) == 0) {
      assertThat(rounded.amount().abs()).isGreaterThan(exact.abs());
    }
  }

  @Property(tries = 500)
  void mixingCurrenciesAlwaysFails(
      @ForAll("madAmounts") Money mad, @ForAll("madAmounts") Money raw) {
    Money eur = new Money(raw.amount(), CurrencyCode.EUR);
    Money usd = new Money(raw.amount(), CurrencyCode.USD);

    assertThatThrownBy(() -> mad.plus(eur)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> mad.minus(usd)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> mad.compareTo(eur)).isInstanceOf(IllegalArgumentException.class);
  }

  @Provide
  Arbitrary<Money> madAmounts() {
    // +/- 1,000,000.00 keeps sums, differences and products comfortably inside the numeric
    // (12,2) range of Money, so properties test arithmetic and not the upper bound.
    return Arbitraries.longs()
        .between(-100_000_000L, 100_000_000L)
        .map(cents -> new Money(BigDecimal.valueOf(cents, 2), CurrencyCode.MAD));
  }

  @Provide
  Arbitrary<BigDecimal> rates() {
    // 0.0000 to 1.0000 inclusive, four decimal places like a commission policy.
    return Arbitraries.integers()
        .between(0, 10_000)
        .map(tenThousandths -> BigDecimal.valueOf(tenThousandths, 4));
  }
}
