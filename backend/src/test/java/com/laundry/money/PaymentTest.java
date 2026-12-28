package com.laundry.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.money.internal.domain.Payment;
import com.laundry.money.internal.domain.PaymentMethod;
import com.laundry.money.internal.domain.PaymentStatus;
import com.laundry.shared.CurrencyCode;
import com.laundry.shared.Money;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentTest {

  private static final UUID ORDER_ID = UUID.randomUUID();
  private static final UUID ACTOR_ID = UUID.randomUUID();
  private static final Instant RECORDED_AT = Instant.parse("2026-12-27T10:15:30Z");
  private static final Money AMOUNT = Money.of("150.00", CurrencyCode.MAD);

  @Test
  void recordedCashIsARecordedCashPayment() {
    Payment payment = Payment.recordedCash(ORDER_ID, AMOUNT, ACTOR_ID, RECORDED_AT);

    assertThat(payment.orderId()).isEqualTo(ORDER_ID);
    assertThat(payment.method()).isEqualTo(PaymentMethod.CASH);
    assertThat(payment.status()).isEqualTo(PaymentStatus.RECORDED);
    assertThat(payment.amount()).isEqualTo(AMOUNT);
    assertThat(payment.recordedBy()).isEqualTo(ACTOR_ID);
    assertThat(payment.recordedAt()).isEqualTo(RECORDED_AT);
    assertThat(payment.externalRef()).isNull();
  }

  @Test
  void paymentAmountMustBePositive() {
    assertThatThrownBy(() ->
            Payment.recordedCash(ORDER_ID, Money.zero(CurrencyCode.MAD), ACTOR_ID, RECORDED_AT))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("positive");
    assertThatThrownBy(() ->
            Payment.recordedCash(
                ORDER_ID, Money.of("-5.00", CurrencyCode.MAD), ACTOR_ID, RECORDED_AT))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("positive");
  }

  @Test
  void recordedCashNeedsAnActorAndTimestamp() {
    assertThatThrownBy(() -> Payment.recordedCash(ORDER_ID, AMOUNT, null, RECORDED_AT))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> Payment.recordedCash(ORDER_ID, AMOUNT, ACTOR_ID, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void nonPendingPaymentsNeedARecordedTimestampAndRecordedPaymentsNeedAnActor() {
    assertThatThrownBy(() ->
            new Payment(
                ORDER_ID, PaymentMethod.CASH, PaymentStatus.RECORDED, AMOUNT, ACTOR_ID, null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("recordedAt");
    assertThatThrownBy(() ->
            new Payment(
                ORDER_ID,
                PaymentMethod.CASH,
                PaymentStatus.RECORDED,
                AMOUNT,
                null,
                RECORDED_AT,
                null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("who recorded");

    Payment pending =
        new Payment(
            ORDER_ID, PaymentMethod.CARD, PaymentStatus.PENDING, AMOUNT, null, null, "card-ref-1");
    assertThat(pending.status()).isEqualTo(PaymentStatus.PENDING);
    assertThat(pending.externalRef()).isEqualTo("card-ref-1");
  }
}
