/**
 * Audit: the append-only audit trail.
 *
 * <p>Listens to domain events and records who did what, when and why. Rows are never updated or
 * deleted. It depends on the modules whose events it records; no module may depend on it.
 */
@ApplicationModule(
    displayName = "Audit",
    allowedDependencies = {
      "identity",
      "provider",
      "booking",
      "fulfilment",
      "custody",
      "money",
      "resolution",
      "shared"
    })
package com.laundry.audit;

import org.springframework.modulith.ApplicationModule;
