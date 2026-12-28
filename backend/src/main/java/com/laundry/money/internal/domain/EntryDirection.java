package com.laundry.money.internal.domain;

/**
 * Side of a ledger line. In double-entry bookkeeping every posting has equal total DEBIT and CREDIT
 * amounts, so the books always balance:
 *
 * <ul>
 *   <li>an ASSET (what the business is owed or owns) increases with DEBIT;
 *   <li>a REVENUE (what the business earned) increases with CREDIT.
 * </ul>
 */
public enum EntryDirection {
  DEBIT,
  CREDIT
}
