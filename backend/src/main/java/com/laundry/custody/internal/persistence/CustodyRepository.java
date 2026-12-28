package com.laundry.custody.internal.persistence;

import com.laundry.custody.internal.domain.RevisionState;
import com.laundry.shared.ConcurrentUpdateException;
import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores custody records, inventory revisions, their items and confirmations.
 *
 * <p>Database guards back up the pure machine (see V006): a locked revision and its children cannot
 * be updated or deleted, a revision can only enter {@code LOCKED} after both parties confirmed,
 * confirmations are append-only, and at most one revision per custody record may await
 * confirmation. Corrections insert a new revision after the previous one is superseded in the same
 * transaction.
 */
@Repository
public class CustodyRepository {

  private static final String REVISION_COLUMNS =
      "id, custody_record_id, revision_number, state, version";

  private static final RowMapper<RevisionRecord> REVISION_MAPPER =
      (rs, rowNum) ->
          new RevisionRecord(
              rs.getObject("id", UUID.class),
              rs.getObject("custody_record_id", UUID.class),
              rs.getInt("revision_number"),
              RevisionState.valueOf(rs.getString("state")),
              rs.getLong("version"));

  private final JdbcClient jdbc;

  public CustodyRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Opens one custody record for an order and returns its id. */
  @Transactional
  public UUID createCustodyRecord(NewCustodyRecord newRecord) {
    return jdbc.sql(
            "INSERT INTO custody_records (order_id, bag_seal, declared_pieces, clause_version)"
                + " VALUES (:orderId, :bagSeal, :declaredPieces, :clauseVersion)"
                + " RETURNING id")
        .param("orderId", newRecord.orderId())
        .param("bagSeal", newRecord.bagSeal())
        .param("declaredPieces", newRecord.declaredPieces())
        .param("clauseVersion", newRecord.clauseVersion())
        .query(UUID.class)
        .single();
  }

  /**
   * Creates the next revision (number = highest existing + 1) in {@code OPEN} state with its item
   * lines. Locks the custody record first so two concurrent submissions on the same record cannot
   * pick the same number.
   */
  @Transactional
  public RevisionRecord createRevision(
      UUID custodyRecordId,
      UUID submittedBy,
      boolean priceDiffersFromQuote,
      BigDecimal totalAmount,
      String currency,
      List<NewRevisionItem> items) {
    var _ =
        jdbc.sql("SELECT id FROM custody_records WHERE id = :id FOR UPDATE")
            .param("id", custodyRecordId)
            .query(UUID.class)
            .optional()
            .orElseThrow(() -> new NoSuchElementException("Custody record " + custodyRecordId));

    int nextNumber =
        jdbc.sql(
                "SELECT COALESCE(MAX(revision_number), 0) + 1"
                    + " FROM custody_revisions WHERE custody_record_id = :custodyRecordId")
            .param("custodyRecordId", custodyRecordId)
            .query(Integer.class)
            .single();

    RevisionRecord revision =
        jdbc.sql(
                "INSERT INTO custody_revisions"
                    + " (custody_record_id, revision_number, submitted_by, price_differs_from_quote,"
                    + "  currency, total_amount)"
                    + " VALUES (:custodyRecordId, :revisionNumber, :submittedBy,"
                    + "         :priceDiffersFromQuote, :currency, :totalAmount)"
                    + " RETURNING "
                    + REVISION_COLUMNS)
            .param("custodyRecordId", custodyRecordId)
            .param("revisionNumber", nextNumber)
            .param("submittedBy", submittedBy)
            .param("priceDiffersFromQuote", priceDiffersFromQuote)
            .param("currency", currency)
            .param("totalAmount", totalAmount)
            .query(REVISION_MAPPER)
            .single();

    for (NewRevisionItem item : items) {
      jdbc.sql(
              "INSERT INTO custody_revision_items"
                  + " (revision_id, garment_ref, garment_category_code, service_type_code,"
                  + "  quantity, unit_price, line_total)"
                  + " VALUES (:revisionId, :garmentRef, :garmentCategoryCode, :serviceTypeCode,"
                  + "         :quantity, :unitPrice, ROUND(:quantity * :unitPrice, 2))")
          .param("revisionId", revision.id())
          .param("garmentRef", item.garmentRef())
          .param("garmentCategoryCode", item.garmentCategoryCode())
          .param("serviceTypeCode", item.serviceTypeCode())
          .param("quantity", item.quantity())
          .param("unitPrice", item.unitPrice())
          .update();
    }

    return revision;
  }

  @Transactional(readOnly = true)
  public Optional<RevisionRecord> findRevision(UUID revisionId) {
    return jdbc.sql("SELECT " + REVISION_COLUMNS + " FROM custody_revisions WHERE id = :id")
        .param("id", revisionId)
        .query(REVISION_MAPPER)
        .optional();
  }

  /**
   * Loads a revision and locks its row until the surrounding transaction ends. Concurrent
   * confirmations for the same revision are serialized here, so exactly one can lock it.
   */
  @Transactional
  public Optional<RevisionRecord> findRevisionForUpdate(UUID revisionId) {
    return jdbc.sql(
            "SELECT " + REVISION_COLUMNS + " FROM custody_revisions WHERE id = :id FOR UPDATE")
        .param("id", revisionId)
        .query(REVISION_MAPPER)
        .optional();
  }

  /**
   * Saves a revision state using optimistic locking on {@code version}. Reaching {@code LOCKED}
   * makes the row immutable from then on.
   *
   * @throws ConcurrentUpdateException if the row changed since {@code expectedVersion} was read
   */
  @Transactional
  public RevisionRecord updateRevisionState(
      UUID revisionId, RevisionState state, long expectedVersion) {
    int rows =
        jdbc.sql(
                "UPDATE custody_revisions"
                    + " SET state = :state, version = version + 1, updated_at = now()"
                    + " WHERE id = :id AND version = :expectedVersion")
            .param("state", state.name())
            .param("id", revisionId)
            .param("expectedVersion", expectedVersion)
            .update();
    if (rows != 1) {
      throw new ConcurrentUpdateException("Inventory revision " + revisionId + " was changed");
    }
    return findRevision(revisionId).orElseThrow();
  }

  /** Appends one party's confirmation. The parent revision must not be locked yet. */
  @Transactional
  public void addConfirmation(UUID revisionId, String party, UUID actorId) {
    jdbc.sql(
            "INSERT INTO custody_confirmations (revision_id, party, actor_id)"
                + " VALUES (:revisionId, :party, :actorId)")
        .param("revisionId", revisionId)
        .param("party", party)
        .param("actorId", actorId)
        .update();
  }
}
