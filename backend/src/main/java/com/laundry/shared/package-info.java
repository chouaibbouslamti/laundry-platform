/**
 * Shared kernel: the few things every module may use.
 *
 * <p>Owns value types {@link com.laundry.shared.Money} (an exact {@code BigDecimal} amount with
 * scale two, bounded to match {@code numeric(12,2)}, which refuses mixed-currency arithmetic) and
 * {@link com.laundry.shared.CurrencyCode} (three uppercase letters). It also provides the {@link
 * java.time.Clock} bean through {@code ClockConfiguration} so services inject time instead of
 * calling {@code Instant.now()} directly.
 *
 * <p>Also holds problem-detail errors, the file-store port and feature flags, and the shared error
 * types {@code IllegalTransitionException} and {@code ConcurrentUpdateException}. It holds
 * <strong>no business rules</strong> and depends on no other module.
 *
 * <p>Marked {@code OPEN} so every module may use it without listing it as a dependency; {@code
 * allowedDependencies = {}} still forbids this module from importing any other.
 */
@ApplicationModule(
    type = ApplicationModule.Type.OPEN,
    allowedDependencies = {})
package com.laundry.shared;

import org.springframework.modulith.ApplicationModule;
