package com.laundry.provider.internal.persistence;

import java.math.BigDecimal;

/** Validated service line ready to be stored on a post. */
public record ProviderPostServiceDraft(
    String serviceCode,
    String label,
    BigDecimal price,
    String currency,
    String unit,
    int sortOrder) {}
