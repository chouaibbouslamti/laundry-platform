package com.laundry.money;

import java.util.List;
import java.util.UUID;

/**
 * Public contract of the money module. Other modules call this interface instead of touching {@code
 * money_*} tables or internal types.
 *
 * <p>At launch every payment is cash at handover: the provider already holds the customer's money,
 * so recording cash books a commission receivable from the provider (DEBIT {@code
 * provider_receivable}) and the platform's revenue (CREDIT {@code platform_revenue}) instead of
 * crediting provider earnings. Provider payouts (and {@code holdPayout()}) arrive with online
 * payments, when the platform actually holds money owed to providers.
 */
public interface MoneyApi {

  /**
   * Records the cash payment for an order at handover.
   *
   * <p>In one transaction it asks {@code fulfilment} to apply {@code RECORD_CASH_PAYMENT} to the
   * order, ensures the order's commission snapshot exists, inserts the payment row and posts the
   * commission journal entry. It is idempotent only in the sense that a second call fails: the
   * order is already paid, so nothing is written twice.
   *
   * @param orderId the order being paid
   * @param recordedBy the actor recording the cash
   * @return the payment id, amount, recorded time, commission snapshot and ledger posting id
   * @throws java.util.NoSuchElementException if no order has this id
   * @throws com.laundry.shared.IllegalTransitionException if the order is on hold, already paid or
   *     not in a state where cash can be recorded
   */
  PaymentReceipt recordCash(UUID orderId, UUID recordedBy);

  /**
   * Posts an arbitrary balanced journal entry. Every line's account code must exist in the chart of
   * accounts, all lines must share one currency and debit must equal credit.
   *
   * @throws IllegalArgumentException if the posting is unbalanced, mixes currencies or names an
   *     unknown account
   */
  PostingReceipt post(PostingRequest request);

  /**
   * Returns the commission snapshot agreed when the order was created.
   *
   * @throws java.util.NoSuchElementException if the order has no commission snapshot
   */
  CommissionSnapshot commissionFor(UUID orderId);

  /**
   * Lists postings that do not balance or mix currencies. The database guard makes this empty for
   * every committed posting; the check is the reconciliation canary ("zero mismatches").
   */
  List<UUID> reconciliationMismatches();
}
