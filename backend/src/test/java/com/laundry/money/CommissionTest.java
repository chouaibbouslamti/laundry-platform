package com.laundry.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.money.internal.domain.Commission;
import com.laundry.money.internal.domain.CommissionPolicy;
import com.laundry.shared.CurrencyCode;
import com.laundry.shared.Money;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CommissionTest {

  private static final Money BASE = Money.of("150.00", CurrencyCode.MAD);

  @Test
  void initialPolicyIsVersionOneAtTenPercent() {
    CommissionPolicy policy = CommissionPolicy.initial();

    assertThat(policy.version()).isEqualTo(1);
    assertThat(policy.rate()).isEqualByComparingTo("0.1000");
    assertThat(policy.rate().scale()).isEqualTo(4);
    assertThat(policy.commissionOn(BASE)).isEqualTo(Money.of("15.00", CurrencyCode.MAD));
  }

  @Test
  void commissionRoundsHalfUpToCents() {
    CommissionPolicy tenPercent = CommissionPolicy.initial();

    // 100.05 * 0.10 = 10.005 -> 10.01
    assertThat(tenPercent.commissionOn(Money.of("100.05", CurrencyCode.MAD)))
        .isEqualTo(Money.of("10.01", CurrencyCode.MAD));
    // 100.04 * 0.10 = 10.004 -> 10.00
    assertThat(tenPercent.commissionOn(Money.of("100.04", CurrencyCode.MAD)))
        .isEqualTo(Money.of("10.00", CurrencyCode.MAD));
    // 12.35 * 0.10 = 1.235 -> 1.24
    assertThat(tenPercent.commissionOn(Money.of("12.35", CurrencyCode.MAD)))
        .isEqualTo(Money.of("1.24", CurrencyCode.MAD));
    // 0.05 * 0.10 = 0.005 -> 0.01
    assertThat(tenPercent.commissionOn(Money.of("0.05", CurrencyCode.MAD)))
        .isEqualTo(Money.of("0.01", CurrencyCode.MAD));
    // 0.04 * 0.10 = 0.004 -> 0.00
    assertThat(tenPercent.commissionOn(Money.of("0.04", CurrencyCode.MAD)))
        .isEqualTo(Money.of("0.00", CurrencyCode.MAD));
  }

  @Test
  void zeroAndFullRatesAreAllowed() {
    CommissionPolicy zero = new CommissionPolicy(2, new BigDecimal("0.0000"));
    CommissionPolicy full = new CommissionPolicy(3, new BigDecimal("1.0000"));

    assertThat(zero.commissionOn(BASE)).isEqualTo(Money.of("0.00", CurrencyCode.MAD));
    assertThat(full.commissionOn(BASE)).isEqualTo(BASE);
  }

  @Test
  void rejectsInvalidPolicies() {
    assertThatThrownBy(() -> new CommissionPolicy(0, new BigDecimal("0.1000")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("version");
    assertThatThrownBy(() -> new CommissionPolicy(-1, new BigDecimal("0.1000")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CommissionPolicy(1, new BigDecimal("-0.0001")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("between 0 and 1");
    assertThatThrownBy(() -> new CommissionPolicy(1, new BigDecimal("1.0001")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CommissionPolicy(1, new BigDecimal("0.12345")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("four decimal places");
    assertThatThrownBy(() -> new CommissionPolicy(1, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejectsNegativeBaseAmounts() {
    CommissionPolicy policy = CommissionPolicy.initial();

    assertThatThrownBy(() -> policy.commissionOn(Money.of("-1.00", CurrencyCode.MAD)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("negative");
  }

  @Test
  void commissionRecordRecomputesAndRejectsInconsistentAmounts() {
    CommissionPolicy policy = CommissionPolicy.initial();
    Commission commission = Commission.of(policy, BASE);

    assertThat(commission.policy()).isEqualTo(policy);
    assertThat(commission.baseAmount()).isEqualTo(BASE);
    assertThat(commission.commissionAmount()).isEqualTo(Money.of("15.00", CurrencyCode.MAD));

    assertThatThrownBy(() -> new Commission(policy, BASE, Money.of("14.99", CurrencyCode.MAD)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("does not match");
  }

  @Test
  void snapshotCarriesAgreedTermsAndValidatesItself() {
    UUID orderId = UUID.randomUUID();
    CommissionSnapshot snapshot =
        new CommissionSnapshot(
            orderId, 1, new BigDecimal("0.1"), BASE, Money.of("15.00", CurrencyCode.MAD));

    assertThat(snapshot.orderId()).isEqualTo(orderId);
    assertThat(snapshot.policyVersion()).isEqualTo(1);
    assertThat(snapshot.rate().scale()).isEqualTo(4);
    assertThat(snapshot.rate()).isEqualByComparingTo("0.1000");
    assertThat(snapshot.commissionAmount()).isEqualTo(Money.of("15.00", CurrencyCode.MAD));

    assertThatThrownBy(() ->
            new CommissionSnapshot(
                orderId, 1, new BigDecimal("0.1000"), BASE, Money.of("15.01", CurrencyCode.MAD)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("does not match");
    assertThatThrownBy(() ->
            new CommissionSnapshot(
                orderId, 1, new BigDecimal("0.1000"), BASE, Money.of("15.00", CurrencyCode.EUR)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            new CommissionSnapshot(
                orderId, 0, new BigDecimal("0.1000"), BASE, Money.of("15.00", CurrencyCode.MAD)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            new CommissionSnapshot(
                orderId,
                1,
                new BigDecimal("0.1000"),
                Money.of("-150.00", CurrencyCode.MAD),
                Money.of("-15.00", CurrencyCode.MAD)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            new CommissionSnapshot(
                orderId, 1, new BigDecimal("0.10001"), BASE, Money.of("15.00", CurrencyCode.MAD)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
