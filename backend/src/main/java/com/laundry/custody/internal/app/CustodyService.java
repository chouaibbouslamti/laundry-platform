package com.laundry.custody.internal.app;

import com.laundry.custody.internal.domain.Party;
import com.laundry.custody.internal.domain.RevisionCommand;
import com.laundry.custody.internal.domain.RevisionState;
import com.laundry.custody.internal.domain.RevisionStateMachine;
import com.laundry.custody.internal.persistence.CustodyRepository;
import com.laundry.custody.internal.persistence.NewCustodyRecord;
import com.laundry.custody.internal.persistence.NewRevisionItem;
import com.laundry.custody.internal.persistence.RevisionRecord;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for custody, inventory revisions and dual confirmation.
 *
 * <p>The important transaction is {@link #confirmRevision}: it locks the revision row, applies the
 * pure {@code RevisionStateMachine}, appends the confirmation and saves the new state. If both
 * parties confirm at the same instant, one transaction waits on the row lock and then sees the
 * other's confirmation, so the second one locks the revision and exactly one lock happens.
 */
@Service
public class CustodyService {

  private final CustodyRepository custody;

  public CustodyService(CustodyRepository custody) {
    this.custody = custody;
  }

  /** Opens custody for an order at collection and returns the custody record id. */
  @Transactional
  public UUID openCustody(NewCustodyRecord newRecord) {
    return custody.createCustodyRecord(newRecord);
  }

  /** Submits a new revision in {@code OPEN} state with its item lines. */
  @Transactional
  public RevisionRecord submitRevision(
      UUID custodyRecordId,
      UUID submittedBy,
      boolean priceDiffersFromQuote,
      BigDecimal totalAmount,
      String currency,
      List<NewRevisionItem> items) {
    return custody.createRevision(
        custodyRecordId, submittedBy, priceDiffersFromQuote, totalAmount, currency, items);
  }

  /**
   * Replaces a not-yet-locked revision with a new corrected revision in one transaction: the
   * previous revision becomes {@code SUPERSEDED} and the new one starts {@code OPEN} with the next
   * revision number. A locked revision cannot be superseded (the machine rejects it).
   */
  @Transactional
  public RevisionRecord submitCorrection(
      UUID previousRevisionId,
      UUID submittedBy,
      boolean priceDiffersFromQuote,
      BigDecimal totalAmount,
      String currency,
      List<NewRevisionItem> items) {
    RevisionRecord previous = custody.findRevisionForUpdate(previousRevisionId).orElseThrow();
    RevisionState superseded =
        RevisionStateMachine.transition(previous.state(), RevisionCommand.SUPERSEDE);
    custody.updateRevisionState(previousRevisionId, superseded, previous.version());
    return custody.createRevision(
        previous.custodyRecordId(),
        submittedBy,
        priceDiffersFromQuote,
        totalAmount,
        currency,
        items);
  }

  /**
   * Records one party's confirmation. The second, distinct party's confirmation locks the revision;
   * the same party cannot confirm twice.
   */
  @Transactional
  public RevisionRecord confirmRevision(UUID revisionId, Party party, UUID actorId) {
    RevisionRecord current = custody.findRevisionForUpdate(revisionId).orElseThrow();
    RevisionCommand command =
        party == Party.CUSTOMER
            ? RevisionCommand.CONFIRM_CUSTOMER
            : RevisionCommand.CONFIRM_PROVIDER;
    RevisionState next = RevisionStateMachine.transition(current.state(), command);
    custody.addConfirmation(revisionId, party.name(), actorId);
    return custody.updateRevisionState(revisionId, next, current.version());
  }

  @Transactional(readOnly = true)
  public RevisionRecord getRevision(UUID revisionId) {
    return custody.findRevision(revisionId).orElseThrow();
  }
}
