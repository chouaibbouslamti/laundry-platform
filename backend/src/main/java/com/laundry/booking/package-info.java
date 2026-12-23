/**
 * Booking: laundry requests and versioned quotations.
 *
 * <p>Turns a customer request (with photos) into one or more priced quotations. Public contract
 * (added in later steps): {@code acceptQuotation()} and the {@code QuotationAccepted} event. {@code
 * fulfilment} reacts to that event in the same transaction, so an accepted quotation becomes an
 * order atomically.
 *
 * <p>Pure request and quotation state machines already live in {@code internal.domain} and are
 * catalogued in {@code docs/state-catalogue.md}.
 */
@ApplicationModule(
    displayName = "Booking",
    allowedDependencies = {"identity", "provider", "shared"})
package com.laundry.booking;

import org.springframework.modulith.ApplicationModule;
