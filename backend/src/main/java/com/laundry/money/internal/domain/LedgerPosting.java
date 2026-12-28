package com.laundry.money.internal.domain;

import com.laundry.shared.CurrencyCode;
import com.laundry.shared.Money;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * One balanced journal posting: a group of lines that share a single currency and whose total DEBIT
 * equals its total CREDIT (the posting sums to zero).
 *
 * <p>The constructor enforces every rule of double-entry bookkeeping, so an unbalanced {@code
 * LedgerPosting} cannot even be created in memory:
 *
 * <ul>
 *   <li>at least two lines (one side alone is never a posting);
 *   <li>every line is positive (enforced by {@link PostingLine});
 *   <li>all lines share the same currency;
 *   <li>total debit equals total credit.
 * </ul>
 *
 * <p>Database migration {@code V010} repeats the same rules at commit time with a deferred
 * constraint trigger, so raw SQL cannot commit an unbalanced posting either.
 */
public record LedgerPosting(UUID orderId, String description, List<PostingLine> lines) {

  public LedgerPosting {
    Objects.requireNonNull(orderId, "orderId");
    Objects.requireNonNull(description, "description");
    if (description.isBlank()) {
      throw new IllegalArgumentException("description must not be blank");
    }
    Objects.requireNonNull(lines, "lines");
    lines = List.copyOf(lines);
    if (lines.size() < 2) {
      throw new IllegalArgumentException(
          "A ledger posting needs at least two lines, got: " + lines.size());
    }

    CurrencyCode currency = lines.getFirst().amount().currency();
    Money debitTotal = Money.zero(currency);
    Money creditTotal = Money.zero(currency);
    for (PostingLine line : lines) {
      if (!line.amount().currency().equals(currency)) {
        throw new IllegalArgumentException(
            "All lines of a posting must share one currency: expected "
                + currency
                + " but found "
                + line.amount().currency());
      }
      if (line.direction() == EntryDirection.DEBIT) {
        debitTotal = debitTotal.plus(line.amount());
      } else {
        creditTotal = creditTotal.plus(line.amount());
      }
    }
    if (!debitTotal.equals(creditTotal)) {
      throw new IllegalArgumentException(
          "Posting is unbalanced: debit " + debitTotal + " != credit " + creditTotal);
    }
  }

  /** The single currency shared by every line. */
  public CurrencyCode currency() {
    return lines.getFirst().amount().currency();
  }

  /** Sum of all DEBIT lines. */
  public Money debitTotal() {
    return totalOf(EntryDirection.DEBIT);
  }

  /** Sum of all CREDIT lines; always equal to {@link #debitTotal()} for a valid posting. */
  public Money creditTotal() {
    return totalOf(EntryDirection.CREDIT);
  }

  private Money totalOf(EntryDirection direction) {
    Money total = Money.zero(currency());
    for (PostingLine line : lines) {
      if (line.direction() == direction) {
        total = total.plus(line.amount());
      }
    }
    return total;
  }
}
