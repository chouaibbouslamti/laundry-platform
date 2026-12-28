package com.laundry.fulfilment.internal.persistence;

import com.laundry.fulfilment.OrderSummary;
import com.laundry.fulfilment.internal.domain.Hold;
import com.laundry.fulfilment.internal.domain.LaundryOrder;
import com.laundry.fulfilment.internal.domain.OrderState;
import com.laundry.fulfilment.internal.domain.PaymentStatus;
import com.laundry.shared.ConcurrentUpdateException;
import com.laundry.shared.CurrencyCode;
import com.laundry.shared.Money;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores orders in {@code fulfilment_orders}.
 *
 * <p>The four aggregate fields live in four columns ({@code state}, {@code hold}, {@code
 * payment_status}, {@code processing_step}) and are mapped to and from the immutable {@link
 * LaundryOrder} record. Database check constraints mirror the aggregate invariants, and the {@code
 * version} column provides optimistic locking.
 */
@Repository
public class OrderRepository {

  private static final String COLUMNS = "id, state, hold, payment_status, processing_step, version";

  private static final RowMapper<OrderRecord> ROW_MAPPER =
      (rs, rowNum) ->
          new OrderRecord(
              rs.getObject("id", UUID.class),
              new LaundryOrder(
                  OrderState.valueOf(rs.getString("state")),
                  Hold.valueOf(rs.getString("hold")),
                  PaymentStatus.valueOf(rs.getString("payment_status")),
                  rs.getInt("processing_step")),
              rs.getLong("version"));

  private static final RowMapper<OrderSummary> SUMMARY_MAPPER =
      (rs, rowNum) ->
          new OrderSummary(
              rs.getObject("id", UUID.class),
              rs.getObject("customer_id", UUID.class),
              rs.getObject("provider_id", UUID.class),
              new Money(
                  rs.getBigDecimal("quoted_amount"),
                  CurrencyCode.of(rs.getString("currency").trim())),
              rs.getBigDecimal("commission_rate"),
              rs.getInt("commission_policy_version"));

  private final JdbcClient jdbc;

  public OrderRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Inserts an order in the initial state {@code AWAITING_COLLECTION}, unpaid, no hold, step 0. */
  @Transactional
  public OrderRecord create(NewOrder newOrder) {
    return jdbc.sql(
            "INSERT INTO fulfilment_orders"
                + " (request_id, quotation_id, customer_id, provider_id, currency, quoted_amount,"
                + "  commission_rate, commission_policy_version)"
                + " VALUES (:requestId, :quotationId, :customerId, :providerId, :currency,"
                + "         :quotedAmount, :commissionRate, :commissionPolicyVersion)"
                + " RETURNING "
                + COLUMNS)
        .param("requestId", newOrder.requestId())
        .param("quotationId", newOrder.quotationId())
        .param("customerId", newOrder.customerId())
        .param("providerId", newOrder.providerId())
        .param("currency", newOrder.currency())
        .param("quotedAmount", newOrder.quotedAmount())
        .param("commissionRate", newOrder.commissionRate())
        .param("commissionPolicyVersion", newOrder.commissionPolicyVersion())
        .query(ROW_MAPPER)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<OrderRecord> findById(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM fulfilment_orders WHERE id = :id")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  /** Loads the public summary (price and commission terms) of an order. */
  @Transactional(readOnly = true)
  public Optional<OrderSummary> findSummaryById(UUID id) {
    return jdbc.sql(
            "SELECT id, customer_id, provider_id, quoted_amount, currency, commission_rate,"
                + " commission_policy_version FROM fulfilment_orders WHERE id = :id")
        .param("id", id)
        .query(SUMMARY_MAPPER)
        .optional();
  }

  /** Loads an order and locks its row until the surrounding transaction ends. */
  @Transactional
  public Optional<OrderRecord> findByIdForUpdate(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM fulfilment_orders WHERE id = :id FOR UPDATE")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  /**
   * Saves all four aggregate fields using optimistic locking on {@code version}. Reaching {@code
   * COMPLETED} also records {@code completed_at}.
   *
   * @throws ConcurrentUpdateException if the row changed since {@code expectedVersion} was read
   */
  @Transactional
  public OrderRecord update(UUID id, LaundryOrder order, long expectedVersion) {
    String completedClause =
        order.state() == OrderState.COMPLETED
            ? ", completed_at = COALESCE(completed_at, now())"
            : "";
    String sql =
        "UPDATE fulfilment_orders"
            + " SET state = :state, hold = :hold, payment_status = :paymentStatus,"
            + "     processing_step = :processingStep, version = version + 1, updated_at = now()"
            + completedClause
            + " WHERE id = :id AND version = :expectedVersion";
    int rows =
        jdbc.sql(sql)
            .param("state", order.state().name())
            .param("hold", order.hold().name())
            .param("paymentStatus", order.paymentStatus().name())
            .param("processingStep", order.processingStep())
            .param("id", id)
            .param("expectedVersion", expectedVersion)
            .update();
    if (rows != 1) {
      throw new ConcurrentUpdateException("Order " + id + " was changed by someone else");
    }
    return findById(id).orElseThrow();
  }
}
