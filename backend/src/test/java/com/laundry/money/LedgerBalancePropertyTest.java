package com.laundry.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.money.internal.domain.EntryDirection;
import com.laundry.money.internal.domain.LedgerPosting;
import com.laundry.money.internal.domain.PostingLine;
import com.laundry.shared.CurrencyCode;
import com.laundry.shared.Money;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property-based proof of the double-entry invariant: every accepted posting sums to zero per
 * currency.
 *
 * <p>Four properties together show that the rule is exact, not just true for hand-picked examples:
 *
 * <ol>
 *   <li>for arbitrary lines, {@link LedgerPosting} accepts them exactly when they are
 *       single-currency and their signed sum is zero;
 *   <li>any single-currency lines can be completed with one balancing line into an accepted posting
 *       whose debit total equals its credit total (and whose net is zero for every currency);
 *   <li>changing any one line of a balanced posting by one cent makes it unbalanced and rejected;
 *   <li>balanced lines in two currencies are still rejected: a posting has exactly one currency.
 * </ol>
 *
 * <p>The invariant is enforced twice: here in pure Java at construction, and again by the deferred
 * database constraint trigger from migration {@code V010} at commit.
 */
class LedgerBalancePropertyTest {

  private static final List<String> ACCOUNTS =
      List.of("provider_receivable", "platform_revenue", "provider_payable");
  private static final List<CurrencyCode> CURRENCIES =
      List.of(CurrencyCode.MAD, CurrencyCode.EUR, CurrencyCode.USD);
  private static final long MAX_CENTS = 1_000_000L;

  @Property(tries = 10_000)
  void arbitraryLinesAreAcceptedExactlyWhenSingleCurrencyAndZeroSum(
      @ForAll("arbitraryLineLists") List<PostingLine> lines) {
    if (isBalancedSingleCurrency(lines)) {
      LedgerPosting posting = new LedgerPosting(UUID.randomUUID(), "property posting", lines);
      assertZeroSum(posting);
    } else {
      assertThatThrownBy(() -> new LedgerPosting(UUID.randomUUID(), "property posting", lines))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Property(tries = 10_000)
  void anySameCurrencyLinesCanBeCompletedIntoAZeroSumPosting(
      @ForAll("sameCurrencyLineLists") List<PostingLine> lines) {
    List<PostingLine> completed = withBalancingLine(lines);

    assertThat(completed.size()).isGreaterThanOrEqualTo(2);
    LedgerPosting posting = new LedgerPosting(UUID.randomUUID(), "completed posting", completed);
    assertZeroSum(posting);
  }

  @Property(tries = 5_000)
  void perturbingOneLineByOneCentBreaksTheBalance(
      @ForAll("sameCurrencyLineLists") List<PostingLine> lines) {
    List<PostingLine> completed = withBalancingLine(lines);
    PostingLine first = completed.getFirst();
    PostingLine bumped =
        new PostingLine(
            first.accountCode(),
            first.direction(),
            first.amount().plus(Money.of("0.01", first.amount().currency())));
    List<PostingLine> unbalanced = new ArrayList<>(completed);
    unbalanced.set(0, bumped);

    assertThatThrownBy(() -> new LedgerPosting(UUID.randomUUID(), "perturbed", unbalanced))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("unbalanced");
  }

  @Property(tries = 1_000)
  void mixedCurrencyPostingsAreRejectedEvenWhenEachCurrencyBalances(
      @ForAll("cents") long debitCents, @ForAll("cents") long creditCents) {
    Money mad = money(debitCents, CurrencyCode.MAD);
    Money eur = money(creditCents, CurrencyCode.EUR);
    List<PostingLine> lines =
        List.of(
            new PostingLine("provider_receivable", EntryDirection.DEBIT, mad),
            new PostingLine("platform_revenue", EntryDirection.CREDIT, mad),
            new PostingLine("provider_receivable", EntryDirection.DEBIT, eur),
            new PostingLine("platform_revenue", EntryDirection.CREDIT, eur));

    assertThatThrownBy(() -> new LedgerPosting(UUID.randomUUID(), "mixed", lines))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("one currency");
  }

  @Provide
  Arbitrary<List<PostingLine>> arbitraryLineLists() {
    return Arbitraries.integers()
        .between(0, 8)
        .flatMap(size -> arbitraryLine().list().ofSize(size));
  }

  @Provide
  Arbitrary<List<PostingLine>> sameCurrencyLineLists() {
    return Arbitraries.of(CURRENCIES)
        .flatMap(currency ->
            Arbitraries.integers()
                .between(1, 8)
                .flatMap(size -> sameCurrencyLine(currency).list().ofSize(size)));
  }

  @Provide
  Arbitrary<Long> cents() {
    return Arbitraries.longs().between(1, MAX_CENTS);
  }

  private static Arbitrary<PostingLine> arbitraryLine() {
    return Arbitraries.of(CURRENCIES).flatMap(LedgerBalancePropertyTest::sameCurrencyLine);
  }

  private static Arbitrary<PostingLine> sameCurrencyLine(CurrencyCode currency) {
    return Arbitraries.of(ACCOUNTS)
        .flatMap(account ->
            Arbitraries.of(EntryDirection.values())
                .flatMap(direction ->
                    Arbitraries.longs()
                        .between(1, MAX_CENTS)
                        .map(amountCents ->
                            new PostingLine(account, direction, money(amountCents, currency)))));
  }

  /** Independent check: at least two lines, one currency, signed sum zero. */
  private static boolean isBalancedSingleCurrency(List<PostingLine> lines) {
    if (lines.size() < 2) {
      return false;
    }
    Map<CurrencyCode, BigDecimal> netByCurrency = new HashMap<>();
    for (PostingLine line : lines) {
      BigDecimal signed =
          line.direction() == EntryDirection.DEBIT
              ? line.amount().amount()
              : line.amount().amount().negate();
      netByCurrency.merge(line.amount().currency(), signed, BigDecimal::add);
    }
    return netByCurrency.size() == 1 && netByCurrency.values().iterator().next().signum() == 0;
  }

  /**
   * Adds one line on the lighter side so that the lines balance, or returns them unchanged when
   * they already balance. Generated lists are non-empty and single-currency.
   */
  private static List<PostingLine> withBalancingLine(List<PostingLine> lines) {
    CurrencyCode currency = lines.getFirst().amount().currency();
    Money debits = Money.zero(currency);
    Money credits = Money.zero(currency);
    for (PostingLine line : lines) {
      if (line.direction() == EntryDirection.DEBIT) {
        debits = debits.plus(line.amount());
      } else {
        credits = credits.plus(line.amount());
      }
    }
    Money difference = debits.minus(credits);
    if (difference.isZero()) {
      return lines;
    }
    List<PostingLine> completed = new ArrayList<>(lines);
    if (difference.isPositive()) {
      completed.add(new PostingLine("platform_revenue", EntryDirection.CREDIT, difference));
    } else {
      completed.add(
          new PostingLine("platform_revenue", EntryDirection.DEBIT, difference.negated()));
    }
    return completed;
  }

  private static void assertZeroSum(LedgerPosting posting) {
    assertThat(posting.lines().size()).isGreaterThanOrEqualTo(2);
    CurrencyCode currency = posting.currency();
    Money net = Money.zero(currency);
    for (PostingLine line : posting.lines()) {
      assertThat(line.amount().currency()).isEqualTo(currency);
      assertThat(line.amount().isPositive()).isTrue();
      net =
          line.direction() == EntryDirection.DEBIT
              ? net.plus(line.amount())
              : net.minus(line.amount());
    }
    assertThat(net.isZero()).isTrue();
    assertThat(posting.debitTotal()).isEqualTo(posting.creditTotal());
    assertThat(posting.debitTotal().minus(posting.creditTotal()).isZero()).isTrue();

    // The same fact expressed per currency: each currency's net is zero, and there is one currency.
    Map<CurrencyCode, Money> netByCurrency = new HashMap<>();
    for (PostingLine line : posting.lines()) {
      Money signed =
          line.direction() == EntryDirection.DEBIT ? line.amount() : line.amount().negated();
      netByCurrency.merge(line.amount().currency(), signed, Money::plus);
    }
    assertThat(netByCurrency).hasSize(1);
    assertThat(netByCurrency.values()).allSatisfy(total -> assertThat(total.isZero()).isTrue());
  }

  private static Money money(long cents, CurrencyCode currency) {
    return new Money(BigDecimal.valueOf(cents, 2), currency);
  }
}
