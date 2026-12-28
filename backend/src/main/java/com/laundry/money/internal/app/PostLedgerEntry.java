package com.laundry.money.internal.app;

import com.laundry.money.PostingReceipt;
import com.laundry.money.PostingRequest;
import com.laundry.money.internal.domain.AccountCodes;
import com.laundry.money.internal.domain.EntryDirection;
import com.laundry.money.internal.domain.LedgerPosting;
import com.laundry.money.internal.domain.PostingLine;
import com.laundry.money.internal.persistence.LedgerRepository;
import com.laundry.shared.Money;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Posts balanced journal entries to the double-entry ledger.
 *
 * <p>A posting is validated by the pure {@link LedgerPosting} type before any SQL runs, then all
 * lines are appended in one transaction. The database repeats the balance check at commit ({@code
 * V010}), so the ledger invariant holds even if a future bug bypasses this service.
 */
@Service
public class PostLedgerEntry {

  private final LedgerRepository ledger;

  public PostLedgerEntry(LedgerRepository ledger) {
    this.ledger = ledger;
  }

  /**
   * Maps the public request to the domain posting and appends it.
   *
   * @throws IllegalArgumentException if the posting is unbalanced, mixes currencies, has fewer than
   *     two lines or names an unknown account
   */
  @Transactional
  public PostingReceipt post(PostingRequest request) {
    Objects.requireNonNull(request, "request");
    List<PostingLine> lines =
        request.lines().stream()
            .map(line ->
                new PostingLine(
                    line.accountCode(), EntryDirection.valueOf(line.side().name()), line.amount()))
            .toList();
    LedgerPosting posting = new LedgerPosting(request.orderId(), request.description(), lines);
    UUID postingId = post(posting);
    return new PostingReceipt(postingId, posting.debitTotal(), posting.creditTotal());
  }

  /**
   * Appends a validated posting, resolving every account code to its account id first. Returns the
   * generated posting id.
   */
  @Transactional
  public UUID post(LedgerPosting posting) {
    Objects.requireNonNull(posting, "posting");
    Map<String, UUID> accountIds = new HashMap<>();
    for (PostingLine line : posting.lines()) {
      accountIds.computeIfAbsent(
          line.accountCode(),
          code ->
              ledger
                  .findAccountByCode(code)
                  .orElseThrow(
                      () -> new IllegalArgumentException("Unknown ledger account: " + code))
                  .id());
    }
    return ledger.insertPosting(posting, accountIds);
  }

  /**
   * Posts the cash-first commission entry for an order: DEBIT {@code provider_receivable} (the
   * provider owes the platform this commission) and CREDIT {@code platform_revenue} (the platform
   * earned it). Both lines are the same amount, so the posting sums to zero.
   */
  @Transactional
  public UUID postCommission(UUID orderId, Money commission) {
    Objects.requireNonNull(orderId, "orderId");
    Objects.requireNonNull(commission, "commission");
    if (!commission.isPositive()) {
      throw new IllegalArgumentException(
          "A commission posting needs a positive amount, got: " + commission);
    }
    LedgerPosting posting =
        new LedgerPosting(
            orderId,
            "Platform commission on order " + orderId,
            List.of(
                new PostingLine(AccountCodes.PROVIDER_RECEIVABLE, EntryDirection.DEBIT, commission),
                new PostingLine(AccountCodes.PLATFORM_REVENUE, EntryDirection.CREDIT, commission)));
    return post(posting);
  }
}
