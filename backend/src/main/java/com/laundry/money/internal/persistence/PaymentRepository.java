package com.laundry.money.internal.persistence;

import com.laundry.money.internal.domain.Payment;
import com.laundry.money.internal.domain.PaymentMethod;
import com.laundry.money.internal.domain.PaymentStatus;
import com.laundry.shared.CurrencyCode;
import com.laundry.shared.Money;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores payments in {@code money_payments}. One row exists per order ({@code order_id} is unique),
 * so the database rejects a second payment for the same order even if two requests race.
 */
@Repository
public class PaymentRepository {

  private static final String COLUMNS =
      "id, order_id, method, status, amount, currency, recorded_by, recorded_at, external_ref,"
          + " version";

  private static final RowMapper<PaymentRecord> ROW_MAPPER =
      (rs, rowNum) -> {
        OffsetDateTime recordedAt = rs.getObject("recorded_at", OffsetDateTime.class);
        Money amount =
            new Money(rs.getBigDecimal("amount"), CurrencyCode.of(rs.getString("currency").trim()));
        Payment payment =
            new Payment(
                rs.getObject("order_id", UUID.class),
                PaymentMethod.valueOf(rs.getString("method")),
                PaymentStatus.valueOf(rs.getString("status")),
                amount,
                rs.getObject("recorded_by", UUID.class),
                recordedAt == null ? null : recordedAt.toInstant(),
                rs.getString("external_ref"));
        return new PaymentRecord(rs.getObject("id", UUID.class), payment, rs.getLong("version"));
      };

  private final JdbcClient jdbc;

  public PaymentRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Inserts a recorded cash payment and returns the stored row. */
  @Transactional
  public PaymentRecord insertCash(UUID orderId, Money amount, UUID recordedBy, Instant recordedAt) {
    return jdbc.sql(
            "INSERT INTO money_payments"
                + " (order_id, method, status, amount, currency, recorded_by, recorded_at)"
                + " VALUES (:orderId, :method, :status, :amount, :currency, :recordedBy,"
                + "         :recordedAt)"
                + " RETURNING "
                + COLUMNS)
        .param("orderId", orderId)
        .param("method", PaymentMethod.CASH.name())
        .param("status", PaymentStatus.RECORDED.name())
        .param("amount", amount.amount())
        .param("currency", amount.currency().value())
        .param("recordedBy", recordedBy)
        .param("recordedAt", OffsetDateTime.ofInstant(recordedAt, ZoneOffset.UTC))
        .query(ROW_MAPPER)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<PaymentRecord> findById(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM money_payments WHERE id = :id")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  @Transactional(readOnly = true)
  public Optional<PaymentRecord> findByOrderId(UUID orderId) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM money_payments WHERE order_id = :orderId")
        .param("orderId", orderId)
        .query(ROW_MAPPER)
        .optional();
  }
}
