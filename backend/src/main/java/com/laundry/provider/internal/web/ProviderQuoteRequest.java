package com.laundry.provider.internal.web;

import java.math.BigDecimal;

/** Provider quote submission payload. */
public record ProviderQuoteRequest(BigDecimal quotedPrice, String quotedCurrency, String note) {

  public ProviderQuoteRequest {
    if (quotedPrice == null || quotedPrice.signum() < 0) {
      throw new IllegalArgumentException("Quoted price must be zero or positive");
    }
    if (quotedCurrency == null || quotedCurrency.isBlank()) {
      throw new IllegalArgumentException("Currency is required");
    }
  }
}
