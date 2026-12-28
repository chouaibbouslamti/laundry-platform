package com.laundry.money.internal.domain;

/** How the customer paid. At launch every payment is {@link #CASH} at handover. */
public enum PaymentMethod {
  CASH,
  CARD,
  ONLINE
}
