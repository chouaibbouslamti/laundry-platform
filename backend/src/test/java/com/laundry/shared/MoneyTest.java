package com.laundry.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

  @Test
  void parsesAndNormalisesToTwoDecimalPlaces() {
    Money fromString = Money.of("150", CurrencyCode.MAD);

    assertThat(fromString).isEqualTo(Money.of("150.00", CurrencyCode.MAD));
    assertThat(fromString).isEqualTo(new Money(new BigDecimal("150.0"), CurrencyCode.MAD));
    assertThat(fromString.amount().scale()).isEqualTo(2);
    assertThat(fromString.toString()).isEqualTo("150.00 MAD");
  }

  @Test
  void rejectsMoreThanTwoDecimalPlacesInsteadOfSilentlyRounding() {
    assertThatThrownBy(() -> Money.of("10.005", CurrencyCode.MAD))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("two decimal places");
    assertThatThrownBy(() -> new Money(new BigDecimal("0.001"), CurrencyCode.MAD))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void enforcesTheNumericTwelveTwoRange() {
    Money maximum = Money.of("9999999999.99", CurrencyCode.MAD);
    assertThat(maximum.isPositive()).isTrue();
    assertThat(Money.of("-9999999999.99", CurrencyCode.MAD).isNegative()).isTrue();

    assertThatThrownBy(() -> Money.of("10000000000.00", CurrencyCode.MAD))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("9999999999.99");
    assertThatThrownBy(() -> Money.of("-10000000000.00", CurrencyCode.MAD))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void addsAndSubtractsExactly() {
    Money price = Money.of("150.00", CurrencyCode.MAD);
    Money commission = Money.of("15.00", CurrencyCode.MAD);
    Money fee = Money.of("0.10", CurrencyCode.MAD);

    assertThat(price.plus(fee)).isEqualTo(Money.of("150.10", CurrencyCode.MAD));
    assertThat(price.minus(commission)).isEqualTo(Money.of("135.00", CurrencyCode.MAD));
    assertThat(fee.plus(fee).plus(fee)).isEqualTo(Money.of("0.30", CurrencyCode.MAD));
  }

  @Test
  void refusesToCombineDifferentCurrencies() {
    Money dirhams = Money.of("10.00", CurrencyCode.MAD);
    Money euros = Money.of("10.00", CurrencyCode.EUR);

    assertThatThrownBy(() -> dirhams.plus(euros))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("MAD")
        .hasMessageContaining("EUR");
    assertThatThrownBy(() -> dirhams.minus(euros)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> dirhams.compareTo(euros)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void multipliesAndRoundsHalfUpToCents() {
    Money base = Money.of("100.05", CurrencyCode.MAD);
    BigDecimal tenPercent = new BigDecimal("0.1000");

    // 100.05 * 0.1000 = 10.005 -> third decimal 5 rounds away from zero
    assertThat(base.times(tenPercent)).isEqualTo(Money.of("10.01", CurrencyCode.MAD));
    // 100.04 * 0.1000 = 10.004 -> rounds down
    assertThat(Money.of("100.04", CurrencyCode.MAD).times(tenPercent))
        .isEqualTo(Money.of("10.00", CurrencyCode.MAD));
    // 12.35 * 0.1000 = 1.235 -> 1.24
    assertThat(Money.of("12.35", CurrencyCode.MAD).times(tenPercent))
        .isEqualTo(Money.of("1.24", CurrencyCode.MAD));
    // 12.34 * 0.1000 = 1.234 -> 1.23
    assertThat(Money.of("12.34", CurrencyCode.MAD).times(tenPercent))
        .isEqualTo(Money.of("1.23", CurrencyCode.MAD));
    // HALF_UP rounds away from zero for negative amounts too: -1.005 -> -1.01
    assertThat(Money.of("-10.05", CurrencyCode.MAD).times(tenPercent))
        .isEqualTo(Money.of("-1.01", CurrencyCode.MAD));
    // Exact product keeps the currency
    assertThat(base.times(tenPercent).currency()).isEqualTo(CurrencyCode.MAD);
  }

  @Test
  void zeroSignNegationAndOrdering() {
    Money zero = Money.zero(CurrencyCode.MAD);

    assertThat(zero).isEqualTo(Money.of("0.00", CurrencyCode.MAD));
    assertThat(zero.isZero()).isTrue();
    assertThat(zero.isPositive()).isFalse();
    assertThat(zero.isNegative()).isFalse();
    assertThat(Money.of("1.00", CurrencyCode.MAD).negated())
        .isEqualTo(Money.of("-1.00", CurrencyCode.MAD));
    assertThat(Money.of("1.00", CurrencyCode.MAD))
        .isGreaterThan(Money.of("0.99", CurrencyCode.MAD));
    assertThat(Money.of("1.00", CurrencyCode.MAD))
        .isEqualByComparingTo(Money.of("1.00", CurrencyCode.MAD));
  }
}
