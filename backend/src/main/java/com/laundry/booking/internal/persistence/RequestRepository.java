package com.laundry.booking.internal.persistence;

import com.laundry.booking.internal.domain.RequestState;
import com.laundry.shared.ConcurrentUpdateException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores laundry requests in {@code booking_requests}.
 *
 * <p>The SQL is explicit on purpose (ADR 016): the repository only loads and saves rows, while the
 * pure {@code RequestStateMachine} decides which state comes next.
 */
@Repository
public class RequestRepository {

  private static final String COLUMNS =
      "id, customer_id, provider_id, state, version, created_at, updated_at";

  private static final RowMapper<RequestRecord> ROW_MAPPER =
      (rs, rowNum) ->
          new RequestRecord(
              rs.getObject("id", UUID.class),
              rs.getObject("customer_id", UUID.class),
              rs.getObject("provider_id", UUID.class),
              RequestState.valueOf(rs.getString("state")),
              rs.getLong("version"),
              rs.getObject("created_at", OffsetDateTime.class).toInstant(),
              rs.getObject("updated_at", OffsetDateTime.class).toInstant());

  private final JdbcClient jdbc;

  public RequestRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Inserts a request in its initial {@code SUBMITTED} state. */
  @Transactional
  public RequestRecord create(NewRequest newRequest) {
    return jdbc.sql(
            "INSERT INTO booking_requests (customer_id, provider_id, transport_mode)"
                + " VALUES (:customerId, :providerId, :transportMode)"
                + " RETURNING "
                + COLUMNS)
        .param("customerId", newRequest.customerId())
        .param("providerId", newRequest.providerId())
        .param("transportMode", newRequest.transportMode())
        .query(ROW_MAPPER)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<RequestRecord> findById(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM booking_requests WHERE id = :id")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  /**
   * Loads a request and locks its row until the surrounding transaction ends. Must be called inside
   * a transaction, usually from an application service.
   */
  @Transactional
  public Optional<RequestRecord> findByIdForUpdate(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM booking_requests WHERE id = :id FOR UPDATE")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  /**
   * Saves the new state using optimistic locking on {@code version}.
   *
   * @throws ConcurrentUpdateException if the row was changed or removed since {@code
   *     expectedVersion} was read
   */
  @Transactional
  public RequestRecord updateState(UUID id, RequestState state, long expectedVersion) {
    int rows =
        jdbc.sql(
                "UPDATE booking_requests"
                    + " SET state = :state, version = version + 1, updated_at = now()"
                    + " WHERE id = :id AND version = :expectedVersion")
            .param("state", state.name())
            .param("id", id)
            .param("expectedVersion", expectedVersion)
            .update();
    if (rows != 1) {
      throw new ConcurrentUpdateException("Booking request " + id + " was changed by someone else");
    }
    return findById(id).orElseThrow();
  }
}
