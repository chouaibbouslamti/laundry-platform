package com.laundry.money.internal.app;

import com.laundry.fulfilment.FulfilmentApi;
import com.laundry.fulfilment.OrderCreated;
import com.laundry.fulfilment.OrderSummary;
import com.laundry.money.CommissionSnapshot;
import com.laundry.money.internal.domain.Commission;
import com.laundry.money.internal.domain.CommissionPolicy;
import com.laundry.money.internal.persistence.CommissionPolicyRecord;
import com.laundry.money.internal.persistence.CommissionRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Takes the commission snapshot when an order is created (and repairs missing snapshots before a
 * cash payment is recorded).
 *
 * <p>The snapshot uses the commission terms stored on the order itself ({@code
 * commission_policy_version} and {@code commission_rate}), never the latest policy. A new policy
 * version therefore prices new orders only; existing orders keep what they agreed to. The row is
 * inserted twice at most: if two transactions race, the unique {@code order_id} lets one win and
 * the other reads the same snapshot back.
 */
@Service
public class ApplyCommission {

  private final CommissionRepository commissions;
  private final FulfilmentApi fulfilment;

  public ApplyCommission(CommissionRepository commissions, FulfilmentApi fulfilment) {
    this.commissions = commissions;
    this.fulfilment = fulfilment;
  }

  /**
   * Runs synchronously inside the transaction that inserted the order, so the order and its
   * commission snapshot commit or roll back together.
   */
  @EventListener
  public void onOrderCreated(OrderCreated event) {
    ensureSnapshot(fulfilment.requireOrder(event.orderId()));
  }

  /** Ensures the snapshot of an order exists and returns it. */
  @Transactional
  public CommissionSnapshot ensureSnapshot(UUID orderId) {
    return ensureSnapshot(fulfilment.requireOrder(orderId));
  }

  /**
   * Ensures the snapshot of an order exists, computing it from the order's agreed terms, and
   * returns the stored snapshot.
   *
   * @throws IllegalStateException if the order's rate and policy version disagree or an existing
   *     snapshot does not match the order's terms
   */
  @Transactional
  public CommissionSnapshot ensureSnapshot(OrderSummary order) {
    Optional<CommissionSnapshot> existing = commissions.findSnapshot(order.id());
    if (existing.isPresent()) {
      return verifyAgreedTerms(existing.get(), order);
    }
    CommissionPolicyRecord policyRecord =
        commissions
            .findPolicyByVersion(order.commissionPolicyVersion())
            .orElseThrow(() ->
                new IllegalStateException(
                    "Order "
                        + order.id()
                        + " references unknown commission policy version "
                        + order.commissionPolicyVersion()));
    CommissionPolicy policy = policyRecord.policy();
    if (policy.rate().compareTo(order.commissionRate()) != 0) {
      throw new IllegalStateException(
          "Order "
              + order.id()
              + " stores commission rate "
              + order.commissionRate()
              + " but policy version "
              + policy.version()
              + " has rate "
              + policy.rate());
    }
    Commission commission = Commission.of(policy, order.quotedAmount());
    CommissionSnapshot snapshot =
        new CommissionSnapshot(
            order.id(),
            policy.version(),
            policy.rate(),
            commission.baseAmount(),
            commission.commissionAmount());
    commissions.insertSnapshotIfAbsent(policyRecord.id(), snapshot);
    CommissionSnapshot saved = commissions.requireSnapshot(order.id());
    if (!saved.equals(snapshot)) {
      throw new IllegalStateException(
          "Commission snapshot of order " + order.id() + " conflicts with the agreed terms");
    }
    return saved;
  }

  /** Returns the stored commission snapshot of an order. */
  @Transactional(readOnly = true)
  public CommissionSnapshot require(UUID orderId) {
    return commissions.requireSnapshot(orderId);
  }

  private static CommissionSnapshot verifyAgreedTerms(
      CommissionSnapshot snapshot, OrderSummary order) {
    boolean matches =
        snapshot.policyVersion() == order.commissionPolicyVersion()
            && snapshot.rate().compareTo(order.commissionRate()) == 0
            && snapshot.baseAmount().equals(order.quotedAmount());
    if (!matches) {
      throw new IllegalStateException(
          "Commission snapshot of order "
              + order.id()
              + " ("
              + snapshot.rate()
              + " of "
              + snapshot.baseAmount()
              + ", policy "
              + snapshot.policyVersion()
              + ") does not match the order terms ("
              + order.commissionRate()
              + " of "
              + order.quotedAmount()
              + ", policy "
              + order.commissionPolicyVersion()
              + ")");
    }
    return snapshot;
  }
}
