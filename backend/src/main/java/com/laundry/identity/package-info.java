/**
 * Identity: users, roles, sessions and saved addresses.
 *
 * <p>Public contract (added in later steps): {@code currentActor()}, {@code requireRole()}. One
 * account may hold several roles. Every other module asks identity who is acting; identity never
 * depends on a domain module.
 */
@ApplicationModule(
    displayName = "Identity",
    allowedDependencies = {"shared"})
package com.laundry.identity;

import org.springframework.modulith.ApplicationModule;
