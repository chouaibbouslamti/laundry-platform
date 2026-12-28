package com.laundry.custody.internal.persistence;

import java.math.BigDecimal;

/**
 * One item line of a new inventory revision. {@code garmentRef} is the stable identity of the
 * physical item across revisions; the catalog codes are snapshots. The line total is computed by
 * the database as {@code round(quantity * unitPrice, 2)}.
 */
public record NewRevisionItem(
    String garmentRef,
    String garmentCategoryCode,
    String serviceTypeCode,
    BigDecimal quantity,
    BigDecimal unitPrice) {}
