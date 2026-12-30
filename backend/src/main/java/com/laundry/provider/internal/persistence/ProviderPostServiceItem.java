package com.laundry.provider.internal.persistence;

import java.math.BigDecimal;
import java.util.UUID;

/** One service and price line attached to a provider post. */
public record ProviderPostServiceItem(
    UUID postId,
    String serviceCode,
    String label,
    BigDecimal price,
    String currency,
    String unit) {}
