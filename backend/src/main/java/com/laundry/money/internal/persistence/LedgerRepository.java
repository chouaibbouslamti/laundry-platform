package com.laundry.money.internal.persistence;

import com.laundry.money.internal.domain.AccountKind;
import com.laundry.money.internal.domain.EntryDirection;
import com.laundry.money.internal.domain.LedgerAccount;
import com.laundry.money.internal.domain.LedgerEntry;
import com.laundry.money.internal.domain.LedgerPosting;
import com.laundry.money.internal.domain.PostingLine;
import com.laundry.shared.CurrencyCode;
import com.laundry.shared.Money;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the chart of accounts ({@code money_ledger_accounts}) and appends journal lines to {@code
 * money_ledger_entries}.
 *
 * <p>Lines are never updated or deleted: an append-only trigger rejects both. The database also
 * checks at commit, through a deferred constraint trigger (migration {@code V010}), that each
 * posting uses exactly one currency and has equal debit and credit totals.
 */
@Repository
public class LedgerRepository {

  private static final RowMapper<LedgerAccount> ACCOUNT_MAPPER =
      (rs, rowNum) ->
          new LedgerAccount(
              rs.getObject("id", UUID.class),
              rs.getString("code"),
              rs.getString("name"),
              AccountKind.valueOf(rs.getString("kind")));

  private static final RowMapper<LedgerEntry> ENTRY_MAPPER =
      (rs, rowNum) -> {
        Money amount =
            new Money(rs.getBigDecimal("amount"), CurrencyCode.of(rs.getString("currency").trim()));
        return new LedgerEntry(
            rs.getObject("id", UUID.class),
            rs.getObject("posting_id", UUID.class),
            rs.getString("code"),
            EntryDirection.valueOf(rs.getString("direction")),
            amount,
            rs.getObject("order_id", UUID.class),
            rs.getString("description"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant());
      };

  private static final String ENTRY_SELECT =
      "SELECT e.id, e.posting_id, a.code, e.direction, e.amount, e.currency, e.order_id,"
          + " e.description, e.created_at"
          + " FROM money_ledger_entries e"
          + " JOIN money_ledger_accounts a ON a.id = e.account_id";

  private final JdbcClient jdbc;

  public LedgerRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  public Optional<LedgerAccount> findAccountByCode(String code) {
    return jdbc.sql("SELECT id, code, name, kind FROM money_ledger_accounts WHERE code = :code")
        .param("code", code)
        .query(ACCOUNT_MAPPER)
        .optional();
  }

  @Transactional(readOnly = true)
  public List<LedgerAccount> findAllAccounts() {
    return jdbc.sql("SELECT id, code, name, kind FROM money_ledger_accounts ORDER BY code")
        .query(ACCOUNT_MAPPER)
        .list();
  }

  /**
   * Appends all lines of one posting under a fresh UUIDv7 posting id and returns that id. The
   * caller must be inside a transaction: the balance check runs at commit.
   */
  @Transactional
  public UUID insertPosting(LedgerPosting posting, Map<String, UUID> accountIds) {
    UUID postingId = jdbc.sql("SELECT uuidv7()").query(UUID.class).single();
    for (PostingLine line : posting.lines()) {
      UUID accountId =
          Objects.requireNonNull(
              accountIds.get(line.accountCode()),
              () -> "Missing account id for ledger account " + line.accountCode());
      jdbc.sql(
              "INSERT INTO money_ledger_entries"
                  + " (posting_id, account_id, direction, amount, currency, order_id, description)"
                  + " VALUES (:postingId, :accountId, :direction, :amount, :currency, :orderId,"
                  + "         :description)")
          .param("postingId", postingId)
          .param("accountId", accountId)
          .param("direction", line.direction().name())
          .param("amount", line.amount().amount())
          .param("currency", line.amount().currency().value())
          .param("orderId", posting.orderId())
          .param("description", posting.description())
          .update();
    }
    return postingId;
  }

  /** Returns the journal lines of one posting in insertion order. */
  @Transactional(readOnly = true)
  public List<LedgerEntry> findByPostingId(UUID postingId) {
    return jdbc.sql(ENTRY_SELECT + " WHERE e.posting_id = :postingId ORDER BY e.created_at, e.id")
        .param("postingId", postingId)
        .query(ENTRY_MAPPER)
        .list();
  }

  /** Returns all journal lines booked against one order in insertion order. */
  @Transactional(readOnly = true)
  public List<LedgerEntry> findByOrderId(UUID orderId) {
    return jdbc.sql(ENTRY_SELECT + " WHERE e.order_id = :orderId ORDER BY e.created_at, e.id")
        .param("orderId", orderId)
        .query(ENTRY_MAPPER)
        .list();
  }

  /**
   * Returns posting ids whose debit total differs from their credit total or that mix currencies.
   * The database guard makes this empty for every committed posting.
   */
  @Transactional(readOnly = true)
  public List<UUID> findUnbalancedPostingIds() {
    return jdbc.sql(
            "SELECT posting_id"
                + " FROM money_ledger_entries"
                + " GROUP BY posting_id"
                + " HAVING COALESCE(SUM(amount) FILTER (WHERE direction = 'DEBIT'), 0)"
                + "        <> COALESCE(SUM(amount) FILTER (WHERE direction = 'CREDIT'), 0)"
                + "    OR COUNT(DISTINCT currency) <> 1")
        .query(UUID.class)
        .list();
  }
}
