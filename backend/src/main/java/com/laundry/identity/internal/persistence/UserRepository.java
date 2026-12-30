package com.laundry.identity.internal.persistence;

import com.laundry.shared.ConcurrentUpdateException;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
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
      "id, phone, email, display_name, is_active, version, created_at, updated_at, token_hash, password_hash";

  private static final String SELECT_COLUMNS =
      "u.id, u.phone, u.email, u.display_name, u.is_active, u.version, u.created_at, u.updated_at,"
          + " u.token_hash, u.password_hash,"
          + " COALESCE((SELECT array_agg(r.role ORDER BY r.role)"
          + "   FROM identity_user_roles r WHERE r.user_id = u.id), ARRAY[]::text[]) AS roles";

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
              rs.getString("password_hash"),
              List.of());

  private static final RowMapper<UserRecord> ROW_MAPPER_WITH_ROLES =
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
              rs.getString("password_hash"),
              roles(rs));

  private final JdbcClient jdbc;

  public UserRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  private static List<String> roles(ResultSet rs) throws SQLException {
    Array array = rs.getArray("roles");
    if (array == null) {
      return List.of();
    }
    Object value = array.getArray();
    if (value instanceof String[] values) {
      return List.of(values);
    }
    return List.of();
  }

  /** Insert a new user in ACTIVE state. Roles are empty until {@link #assignRole} is called. */
  @Transactional
  public UserRecord create(String phone, String email, String displayName, String passwordHash) {
    return jdbc.sql(
            "INSERT INTO identity_users (phone, email, display_name, is_active, password_hash)"
                + " VALUES (:phone, :email, :displayName, true, :passwordHash)"
                + " RETURNING "
                + COLUMNS)
        .param("phone", phone)
        .param("email", email)
        .param("displayName", displayName)
        .param("passwordHash", passwordHash)
        .query(ROW_MAPPER)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<UserRecord> findById(UUID id) {
    return jdbc.sql("SELECT " + SELECT_COLUMNS + " FROM identity_users u WHERE u.id = :id")
        .param("id", id)
        .query(ROW_MAPPER_WITH_ROLES)
        .optional();
  }

  @Transactional(readOnly = true)
  public Optional<UserRecord> findByTokenHash(String tokenHash) {
    return jdbc.sql(
            "SELECT " + SELECT_COLUMNS + " FROM identity_users u WHERE u.token_hash = :token")
        .param("token", tokenHash)
        .query(ROW_MAPPER_WITH_ROLES)
        .optional();
  }

  @Transactional(readOnly = true)
  public Optional<UserRecord> findByEmail(String email) {
    return jdbc.sql(
            "SELECT "
                + SELECT_COLUMNS
                + " FROM identity_users u WHERE lower(u.email) = lower(:email)")
        .param("email", email)
        .query(ROW_MAPPER_WITH_ROLES)
        .optional();
  }

  @Transactional(readOnly = true)
  public Optional<UserRecord> findByPhone(String phone) {
    return jdbc.sql("SELECT " + SELECT_COLUMNS + " FROM identity_users u WHERE u.phone = :phone")
        .param("phone", phone)
        .query(ROW_MAPPER_WITH_ROLES)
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
                    + "     token_hash = :tokenHash, password_hash = :passwordHash"
                    + " WHERE id = :id AND version = :expectedVersion")
            .param("id", id)
            .param("expectedVersion", expectedVersion)
            .param("phone", updated.phone())
            .param("email", updated.email())
            .param("displayName", updated.displayName())
            .param("isActive", updated.isActive())
            .param("tokenHash", updated.tokenHash())
            .param("passwordHash", updated.passwordHash())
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

  /** Assign a role to a user. */
  @Transactional
  public void assignRole(UUID userId, String role) {
    jdbc.sql(
            "INSERT INTO identity_user_roles (user_id, role, granted_at)"
                + " VALUES (:userId, :role, now())")
        .param("userId", userId)
        .param("role", role)
        .update();
  }
}
