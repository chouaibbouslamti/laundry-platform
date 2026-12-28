package com.laundry.custody.internal.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.PostgresTestSupport;
import com.laundry.custody.internal.domain.Party;
import com.laundry.custody.internal.domain.RevisionState;
import com.laundry.custody.internal.persistence.NewCustodyRecord;
import com.laundry.custody.internal.persistence.NewRevisionItem;
import com.laundry.custody.internal.persistence.RevisionRecord;
import com.laundry.shared.IllegalTransitionException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Persistence tests for custody: dual confirmation locks a revision, locked revisions and their
 * children are immutable at the database level, duplicate confirmations and multiple active
 * revisions are rejected by unique indexes, and concurrent confirmations still lock exactly once.
 */
@SpringBootTest
class CustodyIntegrationTest extends PostgresTestSupport {

  @Autowired private CustodyService custody;
  @Autowired private JdbcClient jdbc;

  private static List<NewRevisionItem> items() {
    return List.of(
        new NewRevisionItem(
            "ITEM-1", "SHIRT", "WASH_AND_IRON", new BigDecimal("2.000"), new BigDecimal("12.50")),
        new NewRevisionItem(
            "ITEM-2",
            "TROUSERS",
            "WASH_AND_IRON",
            new BigDecimal("1.000"),
            new BigDecimal("5.00")));
  }

  private UUID openCustody() {
    return custody.openCustody(
        new NewCustodyRecord(UUID.randomUUID(), "SEAL-" + UUID.randomUUID(), 3, 1));
  }

  private RevisionRecord submitRevision(UUID custodyRecordId) {
    return custody.submitRevision(
        custodyRecordId, UUID.randomUUID(), true, new BigDecimal("30.00"), "MAD", items());
  }

  private RevisionRecord lockedRevision(UUID custodyRecordId) {
    RevisionRecord revision = submitRevision(custodyRecordId);
    custody.confirmRevision(revision.id(), Party.CUSTOMER, UUID.randomUUID());
    return custody.confirmRevision(revision.id(), Party.PROVIDER, UUID.randomUUID());
  }

  private int count(String sql, UUID id) {
    return jdbc.sql(sql).param("id", id).query(Integer.class).single();
  }

  @Test
  void dualConfirmationLocksRevisionAndComputesLineTotals() {
    UUID custodyId = openCustody();
    RevisionRecord revision = submitRevision(custodyId);

    assertThat(revision.revisionNumber()).isEqualTo(1);
    assertThat(revision.state()).isEqualTo(RevisionState.OPEN);
    assertThat(revision.version()).isZero();

    BigDecimal firstLineTotal =
        jdbc.sql(
                "SELECT line_total FROM custody_revision_items"
                    + " WHERE revision_id = :id AND garment_ref = 'ITEM-1'")
            .param("id", revision.id())
            .query(BigDecimal.class)
            .single();
    assertThat(firstLineTotal).isEqualByComparingTo("25.00");

    RevisionRecord afterCustomer =
        custody.confirmRevision(revision.id(), Party.CUSTOMER, UUID.randomUUID());
    assertThat(afterCustomer.state()).isEqualTo(RevisionState.CONFIRMED_BY_CUSTOMER);
    assertThat(afterCustomer.version()).isEqualTo(1);

    assertThatThrownBy(
            () -> custody.confirmRevision(revision.id(), Party.CUSTOMER, UUID.randomUUID()))
        .isInstanceOf(IllegalTransitionException.class);
    assertThat(
            count(
                "SELECT count(*)::int FROM custody_confirmations WHERE revision_id = :id",
                revision.id()))
        .isEqualTo(1);

    RevisionRecord locked =
        custody.confirmRevision(revision.id(), Party.PROVIDER, UUID.randomUUID());
    assertThat(locked.state()).isEqualTo(RevisionState.LOCKED);
    assertThat(locked.version()).isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*)::int FROM custody_confirmations WHERE revision_id = :id",
                revision.id()))
        .isEqualTo(2);
    OffsetDateTime lockedAt =
        jdbc.sql("SELECT locked_at FROM custody_revisions WHERE id = :id")
            .param("id", revision.id())
            .query(OffsetDateTime.class)
            .single();
    assertThat(lockedAt).isNotNull();

    assertThatThrownBy(
            () -> custody.confirmRevision(revision.id(), Party.PROVIDER, UUID.randomUUID()))
        .isInstanceOf(IllegalTransitionException.class);
  }

  @Test
  void lockedRevisionAndItsChildrenRejectEveryDatabaseMutation() {
    UUID custodyId = openCustody();
    RevisionRecord locked = lockedRevision(custodyId);
    assertThat(locked.state()).isEqualTo(RevisionState.LOCKED);

    List<Runnable> mutations =
        List.of(
            () ->
                jdbc.sql("UPDATE custody_revisions SET note = 'changed' WHERE id = :id")
                    .param("id", locked.id())
                    .update(),
            () ->
                jdbc.sql("DELETE FROM custody_revisions WHERE id = :id")
                    .param("id", locked.id())
                    .update(),
            () ->
                jdbc.sql(
                        "INSERT INTO custody_revision_items (revision_id, garment_ref,"
                            + " garment_category_code, service_type_code, quantity, unit_price,"
                            + " line_total) VALUES (:id, 'ITEM-3', 'SHIRT', 'DRY_CLEAN', 1, 1, 1)")
                    .param("id", locked.id())
                    .update(),
            () ->
                jdbc.sql("UPDATE custody_revision_items SET quantity = 9 WHERE revision_id = :id")
                    .param("id", locked.id())
                    .update(),
            () ->
                jdbc.sql("DELETE FROM custody_revision_items WHERE revision_id = :id")
                    .param("id", locked.id())
                    .update(),
            () ->
                jdbc.sql(
                        "INSERT INTO custody_confirmations (revision_id, party, actor_id)"
                            + " VALUES (:id, 'CUSTOMER', uuidv7())")
                    .param("id", locked.id())
                    .update(),
            () ->
                jdbc.sql(
                        "UPDATE custody_confirmations SET actor_id = uuidv7() WHERE revision_id = :id")
                    .param("id", locked.id())
                    .update(),
            () ->
                jdbc.sql("DELETE FROM custody_confirmations WHERE revision_id = :id")
                    .param("id", locked.id())
                    .update());

    for (Runnable mutation : mutations) {
      assertThatThrownBy(mutation::run).isInstanceOf(DataIntegrityViolationException.class);
    }

    assertThat(
            count(
                "SELECT count(*)::int FROM custody_revision_items WHERE revision_id = :id",
                locked.id()))
        .isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*)::int FROM custody_confirmations WHERE revision_id = :id",
                locked.id()))
        .isEqualTo(2);
    RevisionRecord stillLocked = custody.getRevision(locked.id());
    assertThat(stillLocked.state()).isEqualTo(RevisionState.LOCKED);
  }

  @Test
  void databaseRefusesToLockWithoutBothConfirmationsOrDuplicateParty() {
    UUID custodyId = openCustody();
    RevisionRecord revision = submitRevision(custodyId);

    assertThatThrownBy(() ->
            jdbc.sql("UPDATE custody_revisions SET state = 'LOCKED' WHERE id = :id")
                .param("id", revision.id())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThat(custody.getRevision(revision.id()).state()).isEqualTo(RevisionState.OPEN);

    jdbc.sql(
            "INSERT INTO custody_confirmations (revision_id, party, actor_id)"
                + " VALUES (:id, 'CUSTOMER', :actorId)")
        .param("id", revision.id())
        .param("actorId", UUID.randomUUID())
        .update();

    assertThatThrownBy(() ->
            jdbc.sql(
                    "INSERT INTO custody_confirmations (revision_id, party, actor_id)"
                        + " VALUES (:id, 'CUSTOMER', :actorId)")
                .param("id", revision.id())
                .param("actorId", UUID.randomUUID())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(() ->
            jdbc.sql(
                    "INSERT INTO custody_revisions (custody_record_id, revision_number,"
                        + " submitted_by, state, currency, total_amount)"
                        + " VALUES (:custodyId, 99, :submittedBy, 'LOCKED', 'MAD', 0)")
                .param("custodyId", custodyId)
                .param("submittedBy", UUID.randomUUID())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void correctionSupersedesPreviousRevisionAndRestartsConfirmation() {
    UUID custodyId = openCustody();
    RevisionRecord first = submitRevision(custodyId);

    RevisionRecord second =
        custody.submitCorrection(
            first.id(), UUID.randomUUID(), false, new BigDecimal("25.00"), "MAD", items());
    assertThat(second.revisionNumber()).isEqualTo(2);
    assertThat(second.state()).isEqualTo(RevisionState.OPEN);
    assertThat(second.id()).isNotEqualTo(first.id());

    RevisionRecord superseded = custody.getRevision(first.id());
    assertThat(superseded.state()).isEqualTo(RevisionState.SUPERSEDED);
    OffsetDateTime supersededAt =
        jdbc.sql("SELECT superseded_at FROM custody_revisions WHERE id = :id")
            .param("id", first.id())
            .query(OffsetDateTime.class)
            .single();
    assertThat(supersededAt).isNotNull();

    assertThatThrownBy(() ->
            jdbc.sql(
                    "INSERT INTO custody_revisions (custody_record_id, revision_number,"
                        + " submitted_by, currency, total_amount)"
                        + " VALUES (:custodyId, 3, :submittedBy, 'MAD', 0)")
                .param("custodyId", custodyId)
                .param("submittedBy", UUID.randomUUID())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);

    custody.confirmRevision(second.id(), Party.CUSTOMER, UUID.randomUUID());
    custody.confirmRevision(second.id(), Party.PROVIDER, UUID.randomUUID());

    assertThatThrownBy(() ->
            custody.submitCorrection(
                second.id(), UUID.randomUUID(), false, new BigDecimal("20.00"), "MAD", items()))
        .isInstanceOf(IllegalTransitionException.class);
    assertThat(
            count(
                "SELECT count(*)::int FROM custody_revisions WHERE custody_record_id = :id",
                custodyId))
        .isEqualTo(2);
  }

  @Test
  void concurrentConfirmationsLockRevisionExactlyOnce() throws Exception {
    UUID custodyId = openCustody();
    RevisionRecord revision = submitRevision(custodyId);

    CyclicBarrier startTogether = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<RevisionRecord>> futures = new ArrayList<>();
      for (Party party : List.of(Party.CUSTOMER, Party.PROVIDER)) {
        futures.add(
            pool.submit(() -> {
              startTogether.await();
              return custody.confirmRevision(revision.id(), party, UUID.randomUUID());
            }));
      }

      List<RevisionState> returnedStates = new ArrayList<>();
      for (Future<RevisionRecord> future : futures) {
        returnedStates.add(future.get().state());
      }

      assertThat(returnedStates)
          .hasSize(2)
          .contains(RevisionState.LOCKED)
          .containsAnyOf(RevisionState.CONFIRMED_BY_CUSTOMER, RevisionState.CONFIRMED_BY_PROVIDER);
    } finally {
      pool.shutdownNow();
    }

    RevisionRecord finalState = custody.getRevision(revision.id());
    assertThat(finalState.state()).isEqualTo(RevisionState.LOCKED);
    assertThat(finalState.version()).isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*)::int FROM custody_confirmations WHERE revision_id = :id",
                revision.id()))
        .isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*)::int FROM custody_revisions"
                    + " WHERE custody_record_id = :id AND state = 'LOCKED'",
                custodyId))
        .isEqualTo(1);
  }
}
