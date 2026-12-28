/**
 * Fulfilment: orders, transport legs, processing steps and holds.
 *
 * <p>Owns the canonical order state machine. Public contract (added in later steps): {@code
 * transition(command)} and {@code placeHold()}. An order stores state, hold, payment status and
 * processing step separately; a hold blocks progress commands and never changes the state, so the
 * order resumes exactly where it stopped.
 *
 * <p>The pure order and transport leg state machines live in {@code internal.domain} and are
 * catalogued in {@code docs/state-catalogue.md}. Persistence (added in Step 4) lives in {@code
 * internal.persistence} ({@code OrderRepository}, {@code TransportLegRepository}) and {@code
 * internal.app} ({@code OrderService}); the tables are {@code fulfilment_*} in migration {@code
 * V005}.
 */
@ApplicationModule(
    displayName = "Fulfilment",
    allowedDependencies = {"identity", "booking", "shared"})
package com.laundry.fulfilment;

import org.springframework.modulith.ApplicationModule;
