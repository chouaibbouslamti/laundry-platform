/**
 * Custody: the trust core of the product.
 *
 * <p>Owns custody records, inventory and its immutable revisions, evidence, and
 * return inspection. Custody opens at collection (sealed bag count); the second
 * confirmation locks a revision and fixes its contents. Public contract (added in
 * later steps): {@code lockRevision()} and the {@code InventoryLocked} event.
 *
 * <p>May call {@code fulfilment} to advance the order, {@code booking} for the
 * accepted quotation prices, and {@code identity} for the acting user.
 */
@ApplicationModule(
        displayName = "Custody",
        allowedDependencies = {"identity", "booking", "fulfilment", "shared"})
package com.laundry.custody;

import org.springframework.modulith.ApplicationModule;
