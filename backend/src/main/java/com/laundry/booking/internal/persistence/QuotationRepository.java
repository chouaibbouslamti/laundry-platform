package com.laundry.booking.internal.persistence;

import com.laundry.booking.internal.domain.QuotationState;
import com.laundry.shared.ConcurrentUpdateException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores versioned quotations in {@code booking_quotations}.
 *
 * <p>Inserting a second {@code SENT} quotation for the same request violates the partial unique
 * index {@code booking_quotations_one_sent_per_request}; the database raises a {@code
 * DataIntegrityViolationException}. Superseding the previous version first (in the same
 * transaction) is the intended flow.
 */
@Repository
public class QuotationRepository {

  private static final String COLUMNS = "id, request_id, version_number, state, version";

  private static final RowMapper<QuotationRecord> ROW_MAPPER =
      (rs, rowNum) ->
          new QuotationRecord(
              rs.getObject("id", UUID.class),
              rs.getObject("request_id", UUID.class),
              rs.getInt("version_number"),
              QuotationState.valueOf(rs.getString("state")),
              rs.getLong("version"));

  private final JdbcClient jdbc;

  public QuotationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Inserts a quotation version in its initial {@code SENT} state. */
  @Transactional
  public QuotationRecord create(NewQuotation newQuotation) {
    return jdbc.sql(
            "INSERT INTO booking_quotations"
                + " (request_id, version_number, currency, subtotal, total, valid_until)"
                + " VALUES (:requestId, :versionNumber, :currency, :subtotal, :total, :validUntil)"
                + " RETURNING "
                + COLUMNS)
        .param("requestId", newQuotation.requestId())
        .param("versionNumber", newQuotation.versionNumber())
        .param("currency", newQuotation.currency())
        .param("subtotal", newQuotation.subtotal())
        .param("total", newQuotation.total())
        .param("validUntil", OffsetDateTime.ofInstant(newQuotation.validUntil(), ZoneOffset.UTC))
        .query(ROW_MAPPER)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<QuotationRecord> findById(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM booking_quotations WHERE id = :id")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  /** Loads a quotation and locks its row until the surrounding transaction ends. */
  @Transactional
  public Optional<QuotationRecord> findByIdForUpdate(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM booking_quotations WHERE id = :id FOR UPDATE")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  /**
   * Saves the new state using optimistic locking on {@code version}. Reaching {@code ACCEPTED} also
   * records {@code accepted_at}.
   *
   * @throws ConcurrentUpdateException if the row changed since {@code expectedVersion} was read
   */
  @Transactional
  public QuotationRecord updateState(UUID id, QuotationState state, long expectedVersion) {
    String sql =
        state == QuotationState.ACCEPTED
            ? "UPDATE booking_quotations"
                + " SET state = :state, accepted_at = now(), version = version + 1,"
                + "     updated_at = now()"
                + " WHERE id = :id AND version = :expectedVersion"
            : "UPDATE booking_quotations"
                + " SET state = :state, version = version + 1, updated_at = now()"
                + " WHERE id = :id AND version = :expectedVersion";
    int rows =
        jdbc.sql(sql)
            .param("state", state.name())
            .param("id", id)
            .param("expectedVersion", expectedVersion)
            .update();
    if (rows != 1) {
      throw new ConcurrentUpdateException("Quotation " + id + " was changed by someone else");
    }
    return findById(id).orElseThrow();
  }
}
