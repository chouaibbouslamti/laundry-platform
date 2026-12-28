package com.laundry.identity.internal.persistence;

import com.laundry.shared.ConcurrentUpdateException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Stores identity_users rows. Every table row starts with the prefix identity_ (ADR 016). */
@Repository
public class UserRepository {

  private static final String COLUMNS =
      "id, phone, email, display_name, is_active, version, created_at, updated_at, token_hash";

  private static final RowMapper<UserRecord> ROW_MAPPER =
      (rs, rowNum) ->
          new UserRecord(
              rs.getObject("id", UUID.class),
              rs.getString("phone"),
              rs.getString("email"),
              rs.getString("display_name"),
              rs.getBoolean("is_active"),
              rs.getLong("version"),
              rs.getObject("created_at", OffsetDateTime.class),
              rs.getObject("updated_at", OffsetDateTime.class),
              rs.getString("token_hash"),
              List.of()); // roles are resolved from identity_user_roles

  private final JdbcClient jdbc;

  public UserRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Insert a new user in ACTIVE state. */
  @Transactional
  public UserRecord create(String phone, String email, String displayName) {
    return jdbc.sql(
            "INSERT INTO identity_users (phone, email, display_name, is_active)"
                + " VALUES (:phone, :email, :displayName, true)"
                + " RETURNING "
                + COLUMNS)
        .param("phone", phone)
        .param("email", email)
        .param("displayName", displayName)
        .query(ROW_MAPPER)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<UserRecord> findById(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM identity_users WHERE id = :id")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  @Transactional(readOnly = true)
  public Optional<UserRecord> findByTokenHash(String tokenHash) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM identity_users WHERE token_hash = :token")
        .param("token", tokenHash)
        .query(ROW_MAPPER)
        .optional();
  }

  /**
   * Optimistic-update-aware save.
   *
   * @throws ConcurrentUpdateException if the row was changed since the expected version was read
   */
  @Transactional
  public UserRecord updateState(UUID id, UserRecord updated, long expectedVersion) {
    int rows =
        jdbc.sql(
                "UPDATE identity_users"
                    + " SET phone = :phone, email = :email, display_name = :displayName,"
                    + "     is_active = :isActive, version = version + 1, updated_at = now(),"
                    + "     token_hash = :tokenHash"
                    + " WHERE id = :id AND version = :expectedVersion")
            .param("id", id)
            .param("expectedVersion", expectedVersion)
            .param("phone", updated.phone())
            .param("email", updated.email())
            .param("displayName", updated.displayName())
            .param("isActive", updated.isActive())
            .param("tokenHash", updated.tokenHash())
            .update();
    if (rows == 0) {
      throw new ConcurrentUpdateException(
          "User " + id + " changed or removed since version " + expectedVersion);
    }
    return updated;
  }

  /** Convenience: direct update without version check (for session token changes). */
  @Transactional
  public void updateTokenHashDirectly(UUID id, String tokenHash) {
    jdbc.sql("UPDATE identity_users SET token_hash = :tokenHash, updated_at = now() WHERE id = :id")
        .param("tokenHash", tokenHash)
        .param("id", id)
        .update();
  }
}
