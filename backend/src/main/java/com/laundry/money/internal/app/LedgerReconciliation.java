package com.laundry.money.internal.app;

import com.laundry.money.internal.persistence.LedgerRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only reconciliation check over the ledger: lists every posting that does not sum to zero or
 * mixes currencies. In a healthy database the list is empty because migration {@code V010} rejects
 * such postings at commit. The scheduled job wrapper arrives with the operations slice.
 */
@Service
public class LedgerReconciliation {

  private final LedgerRepository ledger;

  public LedgerReconciliation(LedgerRepository ledger) {
    this.ledger = ledger;
  }

  @Transactional(readOnly = true)
  public List<UUID> mismatchedPostings() {
    return ledger.findUnbalancedPostingIds();
  }
}
