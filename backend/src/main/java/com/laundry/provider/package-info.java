/**
 * Provider: provider profile, verification, catalog, pricing rules and geo search.
 *
 * <p>Public contract (added in later steps): {@code quoteableServices()}, {@code isListable()}. A
 * provider profile belongs to an identity user; nobody may order from their own profile.
 */
@ApplicationModule(
    displayName = "Provider",
    allowedDependencies = {"identity", "shared"})
package com.laundry.provider;

import org.springframework.modulith.ApplicationModule;
