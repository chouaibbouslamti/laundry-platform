package com.laundry.money.internal.domain;

import com.laundry.shared.Money;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One persisted journal line ({@code money_ledger_entries}) joined with its account code. Lines are
 * append-only: the database rejects every UPDATE and DELETE.
 */
public record LedgerEntry(
    UUID id,
    UUID postingId,
    String accountCode,
    EntryDirection direction,
    Money amount,
    UUID orderId,
    String description,
    Instant createdAt) {

  public LedgerEntry {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(postingId, "postingId");
    Objects.requireNonNull(accountCode, "accountCode");
    Objects.requireNonNull(direction, "direction");
    Objects.requireNonNull(amount, "amount");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A ledger line amount must be positive, got: " + amount);
    }
    Objects.requireNonNull(createdAt, "createdAt");
  }
}
