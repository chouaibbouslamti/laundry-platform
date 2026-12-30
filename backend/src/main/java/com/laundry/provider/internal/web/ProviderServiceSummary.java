package com.laundry.provider.internal.web;

import java.math.BigDecimal;

/** A service offered by a provider with its starting price. */
public record ProviderServiceSummary(
    String code, String name, BigDecimal startingPrice, String currency) {}
