/**
 * Money: payments, the double-entry ledger and commission.
 *
 * <p>Public contract ({@link com.laundry.money.MoneyApi}): {@code recordCash()}, {@code post()},
 * {@code commissionFor()} and {@code reconciliationMismatches()}. The plan's {@code holdPayout()}
 * is deliberately deferred until online payments give the platform money owed to providers. At
 * launch customers pay providers in cash, so the provider keeps the cash and the ledger books a
 * commission receivable from the provider instead of crediting provider earnings.
 *
 * <p>Commission terms are snapshotted when an order is created: {@code ApplyCommission} listens
 * synchronously to fulfilment's {@code OrderCreated} event inside the order-creation transaction
 * and copies the order's agreed rate and policy version (never the latest policy). Migration {@code
 * V010} makes snapshots immutable. Recording cash runs in one transaction: {@code fulfilment}
 * applies {@code RECORD_CASH_PAYMENT} to the order, the payment row is inserted once per order, and
 * a positive commission is posted as DEBIT {@code provider_receivable} / CREDIT {@code
 * platform_revenue} (a zero commission posts nothing because journal lines must be positive).
 *
 * <p>The pure domain types in {@code internal.domain} reject unbalanced, mixed-currency or
 * non-positive ledger lines before any SQL runs. The deferred constraint trigger in migration
 * {@code V010} repeats the balance check at commit, so the append-only ledger stays balanced even
 * against raw SQL. {@code money_earnings} is unused for cash orders.
 */
@ApplicationModule(
    displayName = "Money",
    allowedDependencies = {"identity", "fulfilment", "shared"})
package com.laundry.money;

import org.springframework.modulith.ApplicationModule;
