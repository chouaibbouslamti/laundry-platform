package com.laundry.money;

import com.laundry.shared.Money;
import java.util.Objects;
import java.util.UUID;

/**
 * Result of posting a balanced journal entry: its generated posting id and the equal debit and
 * credit totals.
 */
public record PostingReceipt(UUID postingId, Money debitTotal, Money creditTotal) {

  public PostingReceipt {
    Objects.requireNonNull(postingId, "postingId");
    Objects.requireNonNull(debitTotal, "debitTotal");
    Objects.requireNonNull(creditTotal, "creditTotal");
    if (!debitTotal.equals(creditTotal)) {
      throw new IllegalArgumentException(
          "A posting must balance: debit " + debitTotal + " != credit " + creditTotal);
    }
  }
}
