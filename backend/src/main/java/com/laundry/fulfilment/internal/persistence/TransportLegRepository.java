package com.laundry.fulfilment.internal.persistence;

import com.laundry.fulfilment.internal.domain.TransportLegState;
import com.laundry.shared.ConcurrentUpdateException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores transport legs in {@code fulfilment_transport_legs}. A leg owns its own state and never
 * moves the order by itself; the pure {@code TransportLegStateMachine} decides the next state.
 */
@Repository
public class TransportLegRepository {

  private static final String COLUMNS = "id, order_id, leg_type, state, version";

  private static final RowMapper<TransportLegRecord> ROW_MAPPER =
      (rs, rowNum) ->
          new TransportLegRecord(
              rs.getObject("id", UUID.class),
              rs.getObject("order_id", UUID.class),
              rs.getString("leg_type"),
              TransportLegState.valueOf(rs.getString("state")),
              rs.getLong("version"));

  private final JdbcClient jdbc;

  public TransportLegRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Inserts a leg in its initial {@code PLANNED} state; the order id must exist. */
  @Transactional
  public TransportLegRecord create(NewTransportLeg newLeg) {
    return jdbc.sql(
            "INSERT INTO fulfilment_transport_legs (order_id, leg_type, mode)"
                + " VALUES (:orderId, :legType, :mode)"
                + " RETURNING "
                + COLUMNS)
        .param("orderId", newLeg.orderId())
        .param("legType", newLeg.legType())
        .param("mode", newLeg.mode())
        .query(ROW_MAPPER)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<TransportLegRecord> findById(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM fulfilment_transport_legs WHERE id = :id")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  /** Loads a leg and locks its row until the surrounding transaction ends. */
  @Transactional
  public Optional<TransportLegRecord> findByIdForUpdate(UUID id) {
    return jdbc.sql(
            "SELECT " + COLUMNS + " FROM fulfilment_transport_legs WHERE id = :id FOR UPDATE")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  /**
   * Saves the new state using optimistic locking on {@code version}.
   *
   * @throws ConcurrentUpdateException if the row changed since {@code expectedVersion} was read
   */
  @Transactional
  public TransportLegRecord updateState(UUID id, TransportLegState state, long expectedVersion) {
    int rows =
        jdbc.sql(
                "UPDATE fulfilment_transport_legs"
                    + " SET state = :state, version = version + 1, updated_at = now()"
                    + " WHERE id = :id AND version = :expectedVersion")
            .param("state", state.name())
            .param("id", id)
            .param("expectedVersion", expectedVersion)
            .update();
    if (rows != 1) {
      throw new ConcurrentUpdateException("Transport leg " + id + " was changed by someone else");
    }
    return findById(id).orElseThrow();
  }
}
