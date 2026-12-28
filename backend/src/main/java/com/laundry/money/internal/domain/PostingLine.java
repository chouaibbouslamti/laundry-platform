package com.laundry.money.internal.domain;

import com.laundry.shared.Money;
import java.util.Objects;

/**
 * One line of a ledger posting: an account code, a direction and a strictly positive amount.
 *
 * <p>A line never carries a negative amount; the side of the entry is expressed by {@link
 * EntryDirection}. This mirrors the database check {@code amount > 0} and makes a line impossible
 * to misread (a positive credit instead of a negative debit).
 */
public record PostingLine(String accountCode, EntryDirection direction, Money amount) {

  public PostingLine {
    Objects.requireNonNull(accountCode, "accountCode");
    if (accountCode.isBlank()) {
      throw new IllegalArgumentException("accountCode must not be blank");
    }
    Objects.requireNonNull(direction, "direction");
    Objects.requireNonNull(amount, "amount");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A ledger line amount must be positive, got: " + amount);
    }
  }
}
