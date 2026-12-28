package com.laundry.money.internal.domain;

/** Lifecycle of a payment row in {@code money_payments}. */
public enum PaymentStatus {
  PENDING,
  RECORDED,
  DISPUTED,
  REFUNDED
}
