/**
 * Fulfilment: orders, transport legs, processing steps and holds.
 *
 * <p>Owns the canonical order state machine. Public contract (added in later steps): {@code
 * transition(command)} and {@code placeHold()}. An order stores state, hold, payment status and
 * processing step separately; a hold blocks progress commands and never changes the state, so the
 * order resumes exactly where it stopped.
 */
@ApplicationModule(
    displayName = "Fulfilment",
    allowedDependencies = {"identity", "booking", "shared"})
package com.laundry.fulfilment;

import org.springframework.modulith.ApplicationModule;
