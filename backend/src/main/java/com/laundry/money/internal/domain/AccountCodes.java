package com.laundry.money.internal.domain;

/**
 * Codes of the ledger accounts seeded by migration {@code V007}. The database table {@code
 * money_ledger_accounts} holds the full chart of accounts; postings refer to accounts by these
 * stable codes.
 */
public final class AccountCodes {

  /** Asset: commission the provider owes the platform for cash orders. */
  public static final String PROVIDER_RECEIVABLE = "provider_receivable";

  /** Revenue: commission earned by the platform. */
  public static final String PLATFORM_REVENUE = "platform_revenue";

  private AccountCodes() {}
}
