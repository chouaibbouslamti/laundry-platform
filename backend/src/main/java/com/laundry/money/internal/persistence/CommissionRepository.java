package com.laundry.money.internal.persistence;

import com.laundry.money.CommissionSnapshot;
import com.laundry.money.internal.domain.CommissionPolicy;
import com.laundry.shared.CurrencyCode;
import com.laundry.shared.Money;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores the versioned commission policies ({@code money_commission_policies}) and the per-order
 * snapshots ({@code money_order_commission_snapshots}).
 *
 * <p>Policies are append-only in practice: a new rate is a new version row. Snapshots are immutable
 * at the database level (migration {@code V010}), so changing the policy later never changes an
 * existing order's agreed commission.
 */
@Repository
public class CommissionRepository {

  private static final RowMapper<CommissionPolicyRecord> POLICY_MAPPER =
      (rs, rowNum) ->
          new CommissionPolicyRecord(
              rs.getObject("id", UUID.class),
              new CommissionPolicy(rs.getInt("version"), rs.getBigDecimal("rate")));

  private static final RowMapper<CommissionSnapshot> SNAPSHOT_MAPPER =
      (rs, rowNum) -> {
        CurrencyCode currency = CurrencyCode.of(rs.getString("currency").trim());
        return new CommissionSnapshot(
            rs.getObject("order_id", UUID.class),
            rs.getInt("version"),
            rs.getBigDecimal("rate"),
            new Money(rs.getBigDecimal("base_amount"), currency),
            new Money(rs.getBigDecimal("commission_amount"), currency));
      };

  private final JdbcClient jdbc;

  public CommissionRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Looks up one policy version, for example version 1 seeded by {@code V007}. */
  @Transactional(readOnly = true)
  public Optional<CommissionPolicyRecord> findPolicyByVersion(int version) {
    return jdbc.sql(
            "SELECT id, version, rate FROM money_commission_policies WHERE version = :version")
        .param("version", version)
        .query(POLICY_MAPPER)
        .optional();
  }

  /** Returns the highest policy version, the terms a brand-new order would snapshot. */
  @Transactional(readOnly = true)
  public Optional<CommissionPolicyRecord> findCurrentPolicy() {
    return jdbc.sql(
            "SELECT id, version, rate FROM money_commission_policies"
                + " ORDER BY version DESC LIMIT 1")
        .query(POLICY_MAPPER)
        .optional();
  }

  /** Inserts a new policy version and returns its generated id. */
  @Transactional
  public UUID insertPolicy(CommissionPolicy policy) {
    return jdbc.sql(
            "INSERT INTO money_commission_policies (version, rate)"
                + " VALUES (:version, :rate) RETURNING id")
        .param("version", policy.version())
        .param("rate", policy.rate())
        .query(UUID.class)
        .single();
  }

  /**
   * Inserts the snapshot for an order, or does nothing when a snapshot for that order already
   * exists ({@code order_id} is unique). Returns the number of inserted rows (0 or 1).
   */
  @Transactional
  public int insertSnapshotIfAbsent(UUID policyId, CommissionSnapshot snapshot) {
    return jdbc.sql(
            "INSERT INTO money_order_commission_snapshots"
                + " (order_id, commission_policy_id, rate, base_amount, commission_amount,"
                + "  currency)"
                + " VALUES (:orderId, :policyId, :rate, :baseAmount, :commissionAmount,"
                + "         :currency)"
                + " ON CONFLICT (order_id) DO NOTHING")
        .param("orderId", snapshot.orderId())
        .param("policyId", policyId)
        .param("rate", snapshot.rate())
        .param("baseAmount", snapshot.baseAmount().amount())
        .param("commissionAmount", snapshot.commissionAmount().amount())
        .param("currency", snapshot.baseAmount().currency().value())
        .update();
  }

  /** Loads the snapshot of an order, joining the policy version it was created under. */
  @Transactional(readOnly = true)
  public Optional<CommissionSnapshot> findSnapshot(UUID orderId) {
    return jdbc.sql(
            "SELECT s.order_id, p.version, s.rate, s.base_amount, s.currency, s.commission_amount"
                + " FROM money_order_commission_snapshots s"
                + " JOIN money_commission_policies p ON p.id = s.commission_policy_id"
                + " WHERE s.order_id = :orderId")
        .param("orderId", orderId)
        .query(SNAPSHOT_MAPPER)
        .optional();
  }

  /** Loads the snapshot of an order or throws if none was taken. */
  @Transactional(readOnly = true)
  public CommissionSnapshot requireSnapshot(UUID orderId) {
    return findSnapshot(orderId)
        .orElseThrow(
            () -> new NoSuchElementException("No commission snapshot for order " + orderId));
  }
}
