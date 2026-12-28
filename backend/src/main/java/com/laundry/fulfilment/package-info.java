/**
 * Fulfilment: orders, transport legs, processing steps and holds.
 *
 * <p>Owns the canonical order state machine. An order stores state, hold, payment status and
 * processing step separately; a hold blocks progress commands and never changes the state, so the
 * order resumes exactly where it stopped.
 *
 * <p>Public contract ({@link com.laundry.fulfilment.FulfilmentApi}): {@code requireOrder()} and
 * {@code recordCashPayment()}, together with the {@link com.laundry.fulfilment.OrderSummary} view
 * (parties, agreed price and commission terms) and the {@link com.laundry.fulfilment.OrderCreated}
 * event. Creating an order stores the commission rate and policy version current at that moment and
 * publishes {@code OrderCreated} inside the same transaction; the {@code money} module listens and
 * snapshots the commission, so a later policy version never changes an existing order. When cash is
 * recorded, {@code money} calls {@code recordCashPayment()}: the order row is locked, the pure
 * machine applies {@code RECORD_CASH_PAYMENT} and payment status becomes {@code PAID}.
 *
 * <p>The pure order and transport leg state machines live in {@code internal.domain} and are
 * catalogued in {@code docs/state-catalogue.md}. Persistence (Step 4) lives in {@code
 * internal.persistence} ({@code OrderRepository}, {@code TransportLegRepository}) and {@code
 * internal.app} ({@code OrderService}); the tables are {@code fulfilment_*} in migration {@code
 * V005}.
 */
@ApplicationModule(
    displayName = "Fulfilment",
    allowedDependencies = {"identity", "booking", "shared"})
package com.laundry.fulfilment;

import org.springframework.modulith.ApplicationModule;
