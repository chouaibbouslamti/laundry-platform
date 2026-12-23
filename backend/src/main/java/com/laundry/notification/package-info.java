/**
 * Notification: in-app inbox, chat and outbound channels (push, SMS, email).
 *
 * <p>Listens to domain events from every domain module and owns no business rules. It depends on
 * the modules whose events it reacts to; no module may depend on it.
 */
@ApplicationModule(
    displayName = "Notification",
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
package com.laundry.notification;

import org.springframework.modulith.ApplicationModule;
