package com.laundry.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CurrencyCodeTest {

  @Test
  void acceptsThreeUppercaseLettersAndKnowsTheLaunchCurrencies() {
    assertThat(CurrencyCode.of("MAD")).isEqualTo(CurrencyCode.MAD);
    assertThat(CurrencyCode.of("EUR")).isEqualTo(CurrencyCode.EUR);
    assertThat(CurrencyCode.of("USD")).isEqualTo(CurrencyCode.USD);
    assertThat(CurrencyCode.of("TND").toString()).isEqualTo("TND");
    assertThat(CurrencyCode.of("MAD").value()).isEqualTo("MAD");
  }

  @Test
  void rejectsAnythingElse() {
    assertThatThrownBy(() -> CurrencyCode.of("mad")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CurrencyCode.of("MA")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CurrencyCode.of("MADD")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CurrencyCode.of("M4D")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CurrencyCode.of(" MAD")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CurrencyCode.of("")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CurrencyCode.of(null)).isInstanceOf(NullPointerException.class);
  }
}
