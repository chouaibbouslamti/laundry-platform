package com.laundry.money.internal.domain;

import java.util.Objects;
import java.util.UUID;

/** One account of the chart of accounts ({@code money_ledger_accounts}). */
public record LedgerAccount(UUID id, String code, String name, AccountKind kind) {

  public LedgerAccount {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(kind, "kind");
  }
}
