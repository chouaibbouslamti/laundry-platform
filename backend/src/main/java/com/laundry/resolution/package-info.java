/**
 * Resolution: disputes, compensation and reviews.
 *
 * <p>Public contract (added in later steps): {@code openDispute()}. Sits at the top
 * of the domain dependency graph: it may place holds and close custody through
 * {@code fulfilment} and {@code custody}, and record compensation through {@code money}.
 * No module depends on resolution.
 */
@ApplicationModule(
        displayName = "Resolution",
        allowedDependencies = {"identity", "fulfilment", "custody", "money", "shared"})
package com.laundry.resolution;

import org.springframework.modulith.ApplicationModule;
