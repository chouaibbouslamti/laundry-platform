/**
 * Money: payments, the double-entry ledger and commission.
 *
 * <p>Public contract (added in later steps): {@code recordCash()}, {@code post()}, {@code
 * holdPayout()}. At launch customers pay providers in cash, so the provider holds the money and the
 * ledger books a commission receivable from the provider instead of crediting earnings.
 */
@ApplicationModule(
    displayName = "Money",
    allowedDependencies = {"identity", "fulfilment", "shared"})
package com.laundry.money;

import org.springframework.modulith.ApplicationModule;
