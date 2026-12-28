package com.laundry.money.internal.persistence;

import com.laundry.money.internal.domain.Payment;
import java.util.Objects;
import java.util.UUID;

/** A payment row mapped to its pure {@link Payment} state plus the optimistic-lock version. */
public record PaymentRecord(UUID id, Payment payment, long version) {

  public PaymentRecord {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(payment, "payment");
    if (version < 0) {
      throw new IllegalArgumentException("version must be >= 0, got: " + version);
    }
  }
}
