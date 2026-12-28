package com.laundry.provider.internal.persistence;

import com.laundry.shared.ConcurrentUpdateException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Stores provider_profiles rows. Every table row starts with the prefix provider_ (ADR 016). */
@Repository
public class ProviderRepository {

  private static final String COLUMNS =
      "id, user_id, business_name, legal_name, description, phone, city, address_line, location,"
          + " status, is_listable, max_daily_orders, created_at, updated_at, version";

  private static final RowMapper<ProviderProfileRecord> ROW_MAPPER =
      (rs, rowNum) ->
          new ProviderProfileRecord(
              rs.getObject("id", UUID.class),
              rs.getObject("user_id", UUID.class),
              rs.getString("business_name"),
              rs.getString("legal_name"),
              rs.getString("description"),
              rs.getString("phone"),
              rs.getString("city"),
              rs.getString("address_line"),
              rs.getObject("location"),
              rs.getString("status"),
              rs.getBoolean("is_listable"),
              rs.getInt("max_daily_orders"),
              rs.getObject("created_at", OffsetDateTime.class),
              rs.getObject("updated_at", OffsetDateTime.class),
              rs.getLong("version"));

  private final JdbcClient jdbc;

  public ProviderRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Insert a new provider profile in DRAFT status. */
  @Transactional
  public ProviderProfileRecord createProfile(
      String businessName, String legalName, String city, String userId) {
    // userId is passed as String (UUID string) from the API layer
    return jdbc.sql(
            "INSERT INTO provider_profiles (user_id, business_name, legal_name, city, status)"
                + " VALUES (:userId, :businessName, :legalName, :city, 'DRAFT')"
                + " RETURNING "
                + COLUMNS)
        .param("userId", userId)
        .param("businessName", businessName)
        .param("legalName", legalName)
        .param("city", city)
        .query(ROW_MAPPER)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<ProviderProfileRecord> findById(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM provider_profiles WHERE id = :id")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  @Transactional(readOnly = true)
  public Optional<ProviderProfileRecord> findByUserId(UUID userId) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM provider_profiles WHERE user_id = :userId")
        .param("userId", userId)
        .query(ROW_MAPPER)
        .optional();
  }

  @Transactional(readOnly = true)
  public List<ProviderProfileRecord> findListableProviders(String city) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM provider_profiles"
                + " WHERE is_listable = true AND city = :city")
        .param("city", city)
        .query(ROW_MAPPER)
        .list();
  }

  @Transactional
  public ProviderProfileRecord updateStatus(UUID id, String status, long expectedVersion) {
    int rows =
        jdbc.sql(
                "UPDATE provider_profiles"
                    + " SET status = :status, version = version + 1, updated_at = now()"
                    + " WHERE id = :id AND version = :expectedVersion")
            .param("id", id)
            .param("expectedVersion", expectedVersion)
            .param("status", status)
            .update();
    if (rows == 0) {
      throw new ConcurrentUpdateException(
          "Provider profile " + id + " changed or removed since version " + expectedVersion);
    }
    return findById(id).orElseThrow();
  }

  /** Convenience: direct status update without version check (for admin flow). */
  @Transactional
  public void updateStatusDirectly(UUID id, String status) {
    jdbc.sql("UPDATE provider_profiles SET status = :status, updated_at = now() WHERE id = :id")
        .param("status", status)
        .param("id", id)
        .update();
  }

  /**
   * Sets the {@code is_listable} catalog flag. The database check constraint only allows {@code
   * is_listable = true} while the profile is {@code VERIFIED}.
   */
  @Transactional
  public void setListableDirectly(UUID id, boolean listable) {
    jdbc.sql(
            "UPDATE provider_profiles SET is_listable = :listable, updated_at = now()"
                + " WHERE id = :id")
        .param("listable", listable)
        .param("id", id)
        .update();
  }
}
