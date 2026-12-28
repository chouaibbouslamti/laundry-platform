package com.laundry.money.internal.app;

import com.laundry.money.CommissionSnapshot;
import com.laundry.money.MoneyApi;
import com.laundry.money.PaymentReceipt;
import com.laundry.money.PostingReceipt;
import com.laundry.money.PostingRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * The single bean implementing {@link MoneyApi}. It only delegates to the focused application
 * services, each of which owns its own transaction boundary.
 */
@Service
public class MoneyService implements MoneyApi {

  private final RecordCashPayment recordCashPayment;
  private final PostLedgerEntry postLedgerEntry;
  private final ApplyCommission applyCommission;
  private final LedgerReconciliation reconciliation;

  public MoneyService(
      RecordCashPayment recordCashPayment,
      PostLedgerEntry postLedgerEntry,
      ApplyCommission applyCommission,
      LedgerReconciliation reconciliation) {
    this.recordCashPayment = recordCashPayment;
    this.postLedgerEntry = postLedgerEntry;
    this.applyCommission = applyCommission;
    this.reconciliation = reconciliation;
  }

  @Override
  public PaymentReceipt recordCash(UUID orderId, UUID recordedBy) {
    return recordCashPayment.recordCash(orderId, recordedBy);
  }

  @Override
  public PostingReceipt post(PostingRequest request) {
    return postLedgerEntry.post(request);
  }

  @Override
  public CommissionSnapshot commissionFor(UUID orderId) {
    return applyCommission.require(orderId);
  }

  @Override
  public List<UUID> reconciliationMismatches() {
    return reconciliation.mismatchedPostings();
  }
}
