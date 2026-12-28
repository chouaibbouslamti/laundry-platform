/**
 * Shared kernel: the few things every module may use.
 *
 * <p>Owns value types ({@code Money}, {@code CurrencyCode}), the clock, problem-detail errors, the
 * file-store port and feature flags. It also holds the shared error types {@code
 * IllegalTransitionException} and {@code ConcurrentUpdateException}. It holds <strong>no business
 * rules</strong> and depends on no other module.
 *
 * <p>Marked {@code OPEN} so every module may use it without listing it as a dependency; {@code
 * allowedDependencies = {}} still forbids this module from importing any other.
 */
@ApplicationModule(
    type = ApplicationModule.Type.OPEN,
    allowedDependencies = {})
package com.laundry.shared;

import org.springframework.modulith.ApplicationModule;
