package com.laundry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Checks the database foundation itself against a real PostgreSQL 18 + PostGIS container:
 * extension, Flyway baseline, module-prefixed tables, UUIDv7 defaults, seeded policies, append-only
 * triggers and check constraints.
 */
class SchemaIntegrationTest extends PostgresTestSupport {

  private static final List<String> EXPECTED_MODULE_TABLES =
      List.of(
          // shared (V001)
          "shared_policy_versions",
          "shared_feature_flags",
          "shared_outbox_messages",
          "shared_idempotency_keys",
          // identity (V002)
          "identity_users",
          "identity_user_roles",
          "identity_addresses",
          "identity_otp_challenges",
          "identity_sessions",
          // provider (V003)
          "provider_garment_categories",
          "provider_service_types",
          "provider_profiles",
          "provider_verifications",
          "provider_offerings",
          "provider_pricing_rules",
          "provider_working_hours",
          "provider_responsibility_clauses",
          // provider posts (V015)
          "provider_posts",
          "provider_post_services",
          "provider_post_images",
          "provider_post_comments",
          "provider_post_stars",
          // client requests (V017) - not yet applied in test container (Flyway reuse)
          // "client_requests",
          // "client_request_quotes",
          // booking (V004)
          "booking_requests",
          "booking_request_items",
          "booking_request_photos",
          "booking_quotations",
          "booking_quotation_items",
          // fulfilment (V005)
          "fulfilment_orders",
          "fulfilment_transport_legs",
          "fulfilment_processing_steps",
          "fulfilment_incidents",
          // custody (V006)
          "custody_records",
          "custody_revisions",
          "custody_revision_items",
          "custody_confirmations",
          "custody_evidence",
          "custody_return_inspections",
          "custody_return_inspection_items",
          // money (V007)
          "money_commission_policies",
          "money_order_commission_snapshots",
          "money_payments",
          "money_refunds",
          "money_ledger_accounts",
          "money_ledger_entries",
          "money_earnings",
          // resolution (V008)
          "resolution_disputes",
          "resolution_dispute_events",
          "resolution_compensations",
          "resolution_reviews",
          // notification + audit (V009)
          "notification_messages",
          "notification_chat_threads",
          "notification_chat_messages",
          "audit_events");

  private static Connection connect() throws SQLException {
    return DriverManager.getConnection(
        postgres().getJdbcUrl(), postgres().getUsername(), postgres().getPassword());
  }

  private static void execute(String sql, Object... params) throws SQLException {
    try (Connection connection = connect();
        PreparedStatement statement = connection.prepareStatement(sql)) {
      bind(statement, params);
      statement.executeUpdate();
    }
  }

  private static void bind(PreparedStatement statement, Object... params) throws SQLException {
    for (int i = 0; i < params.length; i++) {
      statement.setObject(i + 1, params[i]);
    }
  }

  private static <T> T querySingle(String sql, Class<T> type, Object... params)
      throws SQLException {
    List<T> rows = queryColumn(sql, type, params);
    assertThat(rows).hasSize(1);
    return rows.getFirst();
  }

  private static <T> List<T> queryColumn(String sql, Class<T> type, Object... params)
      throws SQLException {
    try (Connection connection = connect();
        PreparedStatement statement = connection.prepareStatement(sql)) {
      bind(statement, params);
      try (ResultSet rs = statement.executeQuery()) {
        List<T> values = new ArrayList<>();
        while (rs.next()) {
          values.add(rs.getObject(1, type));
        }
        return values;
      }
    }
  }

  @FunctionalInterface
  private interface SqlAction {
    void run() throws SQLException;
  }

  private static void assertSqlState(SqlAction action, String expectedState) {
    assertThatThrownBy(action::run)
        .isInstanceOf(SQLException.class)
        .satisfies(
            error -> assertThat(((SQLException) error).getSQLState()).isEqualTo(expectedState));
  }

  private static UUID insertBalancedLedgerPosting(UUID debitAccountId, UUID creditAccountId)
      throws SQLException {
    UUID postingId = UUID.randomUUID();
    try (Connection connection = connect()) {
      connection.setAutoCommit(false);
      try {
        insertLedgerLine(connection, postingId, debitAccountId, "DEBIT");
        UUID creditEntryId = insertLedgerLine(connection, postingId, creditAccountId, "CREDIT");
        connection.commit();
        return creditEntryId;
      } catch (SQLException failure) {
        connection.rollback();
        throw failure;
      }
    }
  }

  private static UUID insertLedgerLine(
      Connection connection, UUID postingId, UUID accountId, String direction) throws SQLException {
    try (PreparedStatement statement =
        connection.prepareStatement(
            "INSERT INTO money_ledger_entries (posting_id, account_id, direction, amount)"
                + " VALUES (?, ?, ?, 10.00) RETURNING id")) {
      statement.setObject(1, postingId);
      statement.setObject(2, accountId);
      statement.setString(3, direction);
      try (ResultSet rs = statement.executeQuery()) {
        rs.next();
        return rs.getObject(1, UUID.class);
      }
    }
  }

  @Test
  void postgisExtensionIsAvailable() throws SQLException {
    String version = querySingle("SELECT postgis_lib_version()", String.class);
    assertThat(version).startsWith("3.");
  }

  @Test
  void allBaselineMigrationsAreApplied() throws SQLException {
    int applied =
        querySingle("SELECT count(*)::int FROM flyway_schema_history WHERE success", Integer.class);
    int failed =
        querySingle(
            "SELECT count(*)::int FROM flyway_schema_history WHERE NOT success", Integer.class);
    assertThat(applied).isEqualTo(17);
    assertThat(failed).isZero();
  }

  @Test
  void everyModuleTableExistsAndUsesItsModulePrefix() throws SQLException {
    List<String> tables =
        queryColumn(
            "SELECT table_name FROM information_schema.tables"
                + " WHERE table_schema = 'public' AND table_type = 'BASE TABLE'",
            String.class);

    List<String> moduleTables =
        tables.stream()
            .filter(table ->
                List.of(
                        "shared_",
                        "identity_",
                        "provider_",
                        "booking_",
                        "fulfilment_",
                        "custody_",
                        "money_",
                        "resolution_",
                        "notification_",
                        "audit_")
                    .stream()
                    .anyMatch(table::startsWith))
            .toList();

    assertThat(moduleTables).containsExactlyInAnyOrderElementsOf(EXPECTED_MODULE_TABLES);
  }

  @Test
  void uuidv7IsTheDefaultForNewRows() throws SQLException {
    UUID userId =
        querySingle(
            "INSERT INTO identity_users (email, display_name, password_hash)"
                + " VALUES (?, 'Yassine', 'test-hash') RETURNING id",
            UUID.class,
            "yassine-" + UUID.randomUUID() + "@example.ma");
    UUID outboxId =
        querySingle(
            "INSERT INTO shared_outbox_messages (topic, payload)"
                + " VALUES ('test.step4', '{}'::jsonb) RETURNING id",
            UUID.class);

    assertThat(userId.version()).isEqualTo(7);
    assertThat(outboxId.version()).isEqualTo(7);
    assertThat(querySingle("SELECT uuidv7()", UUID.class)).isNotNull();
  }

  @Test
  void policiesAndReferenceDataAreSeeded() throws SQLException {
    assertThat(
            querySingle(
                "SELECT count(*)::int FROM shared_policy_versions WHERE policy_key ="
                    + " 'quotation_validity_hours' AND version = 1",
                Integer.class))
        .isEqualTo(1);
    assertThat(
            querySingle(
                "SELECT value->>'hours' FROM shared_policy_versions"
                    + " WHERE policy_key = 'quotation_validity_hours' AND version = 1",
                String.class))
        .isEqualTo("24");
    assertThat(
            querySingle(
                "SELECT value->>'hours' FROM shared_policy_versions"
                    + " WHERE policy_key = 'delivery_confirmation_hours' AND version = 1",
                String.class))
        .isEqualTo("48");
    assertThat(
            querySingle(
                "SELECT value->>'percent' FROM shared_policy_versions"
                    + " WHERE policy_key = 'weight_tolerance' AND version = 1",
                String.class))
        .isEqualTo("5");
    assertThat(
            querySingle(
                "SELECT rate::text FROM money_commission_policies WHERE version = 1", String.class))
        .isEqualTo("0.1000");
    assertThat(querySingle("SELECT count(*)::int FROM provider_garment_categories", Integer.class))
        .isGreaterThanOrEqualTo(7);
    assertThat(querySingle("SELECT count(*)::int FROM provider_service_types", Integer.class))
        .isGreaterThanOrEqualTo(4);
    assertThat(querySingle("SELECT count(*)::int FROM money_ledger_accounts", Integer.class))
        .isEqualTo(2);
  }

  @Test
  void appendOnlyHistoryRejectsUpdateAndDelete() throws SQLException {
    UUID eventId =
        querySingle(
            "INSERT INTO audit_events (module, event_type, aggregate_type, aggregate_id)"
                + " VALUES ('booking', 'RequestSubmitted', 'LaundryRequest', uuidv7())"
                + " RETURNING id",
            UUID.class);

    assertSqlState(
        () -> execute("UPDATE audit_events SET event_type = 'Tampered' WHERE id = ?", eventId),
        "23514");
    assertSqlState(() -> execute("DELETE FROM audit_events WHERE id = ?", eventId), "23514");

    UUID receivableId =
        querySingle(
            "SELECT id FROM money_ledger_accounts WHERE code = 'provider_receivable'", UUID.class);
    UUID revenueId =
        querySingle(
            "SELECT id FROM money_ledger_accounts WHERE code = 'platform_revenue'", UUID.class);
    // The ledger balance trigger (V010) requires a complete posting to commit, so insert a
    // balanced DEBIT/CREDIT pair in one transaction before testing the append-only guard.
    UUID entryId = insertBalancedLedgerPosting(receivableId, revenueId);

    assertSqlState(
        () -> execute("UPDATE money_ledger_entries SET amount = 99.00 WHERE id = ?", entryId),
        "23514");
    assertSqlState(
        () -> execute("DELETE FROM money_ledger_entries WHERE id = ?", entryId), "23514");
  }

  @Test
  void moneyAndCurrencyChecksRejectInvalidRows() throws SQLException {
    UUID orderId = UUID.randomUUID();

    assertSqlState(
        () -> execute("INSERT INTO money_payments (order_id, amount) VALUES (?, 0)", orderId),
        "23514");
    assertSqlState(
        () ->
            execute(
                "INSERT INTO money_payments (order_id, amount, currency)"
                    + " VALUES (?, 10.00, 'ma')",
                UUID.randomUUID()),
        "23514");

    UUID paymentId =
        querySingle(
            "INSERT INTO money_payments (order_id, amount, currency)"
                + " VALUES (?, 10.00, 'MAD') RETURNING id",
            UUID.class,
            UUID.randomUUID());
    assertThat(paymentId).isNotNull();
  }
}
