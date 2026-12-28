package com.laundry.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.money.internal.domain.AccountCodes;
import com.laundry.money.internal.domain.EntryDirection;
import com.laundry.money.internal.domain.LedgerPosting;
import com.laundry.money.internal.domain.PostingLine;
import com.laundry.shared.CurrencyCode;
import com.laundry.shared.Money;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LedgerPostingTest {

  private static final UUID ORDER_ID = UUID.randomUUID();
  private static final Money FIFTEEN = Money.of("15.00", CurrencyCode.MAD);

  private static LedgerPosting posting(PostingLine... lines) {
    return new LedgerPosting(ORDER_ID, "Test posting", List.of(lines));
  }

  @Test
  void acceptsABalancedTwoLinePosting() {
    LedgerPosting posting =
        posting(
            new PostingLine(AccountCodes.PROVIDER_RECEIVABLE, EntryDirection.DEBIT, FIFTEEN),
            new PostingLine(AccountCodes.PLATFORM_REVENUE, EntryDirection.CREDIT, FIFTEEN));

    assertThat(posting.currency()).isEqualTo(CurrencyCode.MAD);
    assertThat(posting.debitTotal()).isEqualTo(FIFTEEN);
    assertThat(posting.creditTotal()).isEqualTo(FIFTEEN);
    assertThat(posting.debitTotal().minus(posting.creditTotal()).isZero()).isTrue();
    assertThat(posting.lines()).hasSize(2);
  }

  @Test
  void acceptsMultiLinePostingsWhenTotalsMatch() {
    LedgerPosting posting =
        posting(
            new PostingLine(
                AccountCodes.PROVIDER_RECEIVABLE,
                EntryDirection.DEBIT,
                Money.of("7.00", CurrencyCode.MAD)),
            new PostingLine(
                AccountCodes.PROVIDER_RECEIVABLE,
                EntryDirection.DEBIT,
                Money.of("3.00", CurrencyCode.MAD)),
            new PostingLine(
                AccountCodes.PLATFORM_REVENUE,
                EntryDirection.CREDIT,
                Money.of("10.00", CurrencyCode.MAD)));

    assertThat(posting.debitTotal()).isEqualTo(Money.of("10.00", CurrencyCode.MAD));
    assertThat(posting.creditTotal()).isEqualTo(Money.of("10.00", CurrencyCode.MAD));
  }

  @Test
  void rejectsFewerThanTwoLines() {
    assertThatThrownBy(() -> posting())
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("at least two lines");
    assertThatThrownBy(() ->
            posting(new PostingLine(AccountCodes.PLATFORM_REVENUE, EntryDirection.CREDIT, FIFTEEN)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("at least two lines");
  }

  @Test
  void rejectsAnUnbalancedPosting() {
    assertThatThrownBy(() ->
            posting(
                new PostingLine(
                    AccountCodes.PROVIDER_RECEIVABLE,
                    EntryDirection.DEBIT,
                    Money.of("15.00", CurrencyCode.MAD)),
                new PostingLine(
                    AccountCodes.PLATFORM_REVENUE,
                    EntryDirection.CREDIT,
                    Money.of("15.01", CurrencyCode.MAD))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("unbalanced");
  }

  @Test
  void rejectsAPostingThatMixesCurrenciesEvenWhenEachSideMatches() {
    assertThatThrownBy(() ->
            posting(
                new PostingLine(
                    AccountCodes.PROVIDER_RECEIVABLE,
                    EntryDirection.DEBIT,
                    Money.of("15.00", CurrencyCode.MAD)),
                new PostingLine(
                    AccountCodes.PLATFORM_REVENUE,
                    EntryDirection.CREDIT,
                    Money.of("15.00", CurrencyCode.EUR))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("currency");
  }

  @Test
  void rejectsZeroOrNegativeLineAmounts() {
    assertThatThrownBy(() ->
            new PostingLine(
                AccountCodes.PLATFORM_REVENUE, EntryDirection.CREDIT, Money.zero(CurrencyCode.MAD)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("positive");
    assertThatThrownBy(() ->
            new PostingLine(
                AccountCodes.PLATFORM_REVENUE,
                EntryDirection.CREDIT,
                Money.of("-1.00", CurrencyCode.MAD)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("positive");
  }

  @Test
  void rejectsBlankDescriptionsAndAccountCodes() {
    assertThatThrownBy(() -> new LedgerPosting(ORDER_ID, " ", List.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("description");
    assertThatThrownBy(
            () -> new PostingLine(" ", EntryDirection.DEBIT, Money.of("1.00", CurrencyCode.MAD)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("accountCode");
  }

  @Test
  void defensivelyCopiesTheLineList() {
    List<PostingLine> mutable = new ArrayList<>();
    mutable.add(new PostingLine(AccountCodes.PROVIDER_RECEIVABLE, EntryDirection.DEBIT, FIFTEEN));
    mutable.add(new PostingLine(AccountCodes.PLATFORM_REVENUE, EntryDirection.CREDIT, FIFTEEN));

    LedgerPosting posting = new LedgerPosting(ORDER_ID, "Copy check", mutable);
    mutable.clear();

    assertThat(posting.lines()).hasSize(2);
    assertThatThrownBy(() -> posting.lines().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
