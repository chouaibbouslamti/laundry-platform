package com.laundry.money;

import com.laundry.shared.Money;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Request to post one balanced journal entry through {@link MoneyApi#post(PostingRequest)}.
 *
 * <p>Balancedness (at least two lines, one currency, debit total equal to credit total) is checked
 * by the ledger domain type and again by the database at commit, so this request only protects its
 * own shape.
 */
public record PostingRequest(UUID orderId, String description, List<Line> lines) {

  public PostingRequest {
    Objects.requireNonNull(orderId, "orderId");
    Objects.requireNonNull(description, "description");
    if (description.isBlank()) {
      throw new IllegalArgumentException("description must not be blank");
    }
    Objects.requireNonNull(lines, "lines");
    lines = List.copyOf(lines);
  }

  /** One side of a journal entry: an account code, DEBIT or CREDIT, and a positive amount. */
  public record Line(String accountCode, Side side, Money amount) {

    public Line {
      Objects.requireNonNull(accountCode, "accountCode");
      if (accountCode.isBlank()) {
        throw new IllegalArgumentException("accountCode must not be blank");
      }
      Objects.requireNonNull(side, "side");
      Objects.requireNonNull(amount, "amount");
    }
  }

  /** Side of a ledger line. */
  public enum Side {
    DEBIT,
    CREDIT
  }
}
