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

  /**
   * Insert a DRAFT provider profile from a signup, including phone, address and the pinned map
   * location (longitude/latitude in WGS84).
   */
  @Transactional
  public UUID createDraftProfile(
      UUID userId,
      String businessName,
      String phone,
      String city,
      String addressLine,
      double latitude,
      double longitude) {
    return jdbc.sql(
            "INSERT INTO provider_profiles"
                + " (user_id, business_name, phone, city, address_line, location, status,"
                + "  is_listable)"
                + " VALUES (:userId, :businessName, :phone, :city, :addressLine,"
                + "  ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, 'DRAFT', false)"
                + " RETURNING id")
        .param("userId", userId)
        .param("businessName", businessName)
        .param("phone", phone)
        .param("city", city)
        .param("addressLine", addressLine)
        .param("lat", latitude)
        .param("lng", longitude)
        .query(UUID.class)
        .single();
  }

  /**
   * Public discovery search: only VERIFIED + listable providers. Optional city prefix filter
   * (case-insensitive) and optional proximity filter ordered by distance from (lat, lng).
   */
  @Transactional(readOnly = true)
  public List<ProviderSearchRow> searchListable(
      String city, Double latitude, Double longitude, double radiusKm, int limit) {
    boolean hasGeo = latitude != null && longitude != null;
    StringBuilder sql =
        new StringBuilder(
            "SELECT p.id, p.business_name, p.description, p.city, p.address_line,"
                + " CASE WHEN p.location IS NULL THEN NULL"
                + "      ELSE ST_Y(p.location::geometry) END AS latitude,"
                + " CASE WHEN p.location IS NULL THEN NULL"
                + "      ELSE ST_X(p.location::geometry) END AS longitude");
    if (hasGeo) {
      sql.append(
          ", ST_Distance(p.location, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography)"
              + " / 1000.0 AS distance_km");
    } else {
      sql.append(", NULL::double precision AS distance_km");
    }
    sql.append(" FROM provider_profiles p WHERE p.is_listable = true AND p.status = 'VERIFIED'");
    if (city != null) {
      sql.append(" AND lower(p.city) LIKE lower(:city) || '%'");
    }
    if (hasGeo) {
      sql.append(
          " AND p.location IS NOT NULL"
              + " AND ST_DWithin(p.location,"
              + "   ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, :radiusMeters)");
    }
    if (hasGeo) {
      sql.append(" ORDER BY distance_km ASC NULLS LAST, p.business_name ASC");
    } else {
      sql.append(" ORDER BY p.business_name ASC");
    }
    sql.append(" LIMIT :limit");

    var spec = jdbc.sql(sql.toString()).param("limit", limit);
    if (city != null) {
      spec = spec.param("city", city);
    }
    if (hasGeo) {
      spec =
          spec.param("lng", longitude)
              .param("lat", latitude)
              .param("radiusMeters", radiusKm * 1000.0);
    }
    return spec.query((rs, rowNum) ->
            new ProviderSearchRow(
                rs.getObject("id", UUID.class),
                rs.getString("business_name"),
                rs.getString("description"),
                rs.getString("city"),
                rs.getString("address_line"),
                rs.getObject("latitude", Double.class),
                rs.getObject("longitude", Double.class),
                rs.getObject("distance_km", Double.class)))
        .list();
  }

  /** Distinct cities that currently have at least one listable provider. */
  @Transactional(readOnly = true)
  public List<String> findListableCities() {
    return jdbc.sql(
            "SELECT DISTINCT city FROM provider_profiles"
                + " WHERE is_listable = true AND status = 'VERIFIED'"
                + " ORDER BY city ASC")
        .query(String.class)
        .list();
  }

  /** Minimum active price per service type for the given providers (for discovery cards). */
  @Transactional(readOnly = true)
  public List<ProviderOfferingSummary> findOfferingSummaries(List<UUID> providerIds) {
    if (providerIds.isEmpty()) {
      return List.of();
    }
    StringBuilder placeholders = new StringBuilder();
    for (int i = 0; i < providerIds.size(); i++) {
      if (i > 0) {
        placeholders.append(", ");
      }
      placeholders.append(":id").append(i);
    }
    String sql =
        "SELECT o.provider_id, st.code AS service_code, st.name_fr AS service_name,"
            + " MIN(o.base_price) AS starting_price, MIN(o.currency) AS currency"
            + " FROM provider_offerings o"
            + " JOIN provider_service_types st ON st.id = o.service_type_id"
            + " WHERE o.active = true AND o.provider_id IN ("
            + placeholders
            + ")"
            + " GROUP BY o.provider_id, st.code, st.name_fr"
            + " ORDER BY o.provider_id, st.code";
    var spec = jdbc.sql(sql);
    for (int i = 0; i < providerIds.size(); i++) {
      spec = spec.param("id" + i, providerIds.get(i));
    }
    return spec.query(
            (rs, rowNum) -> {
              String currency = rs.getString("currency");
              return new ProviderOfferingSummary(
                  rs.getObject("provider_id", UUID.class),
                  rs.getString("service_code"),
                  rs.getString("service_name"),
                  rs.getBigDecimal("starting_price"),
                  currency == null ? null : currency.trim());
            })
        .list();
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

  /** Own profile for the provider dashboard, with decoded coordinates and verification status. */
  @Transactional(readOnly = true)
  public Optional<ProviderOwnProfile> findOwnProfileByUserId(UUID userId) {
    return jdbc.sql(
            "SELECT p.id, p.business_name, p.description, p.phone, p.city, p.address_line,"
                + " CASE WHEN p.location IS NULL THEN NULL"
                + "      ELSE ST_Y(p.location::geometry) END AS latitude,"
                + " CASE WHEN p.location IS NULL THEN NULL"
                + "      ELSE ST_X(p.location::geometry) END AS longitude,"
                + " p.status, p.is_listable, p.created_at"
                + " FROM provider_profiles p WHERE p.user_id = :userId")
        .param("userId", userId)
        .query((rs, rowNum) ->
            new ProviderOwnProfile(
                rs.getObject("id", UUID.class),
                rs.getString("business_name"),
                rs.getString("description"),
                rs.getString("phone"),
                rs.getString("city"),
                rs.getString("address_line"),
                rs.getObject("latitude", Double.class),
                rs.getObject("longitude", Double.class),
                rs.getString("status"),
                rs.getBoolean("is_listable"),
                rs.getObject("created_at", OffsetDateTime.class)))
        .optional();
  }

  /** Public provider profile with post and Clean-star aggregates. */
  @Transactional(readOnly = true)
  public Optional<ProviderPublicProfile> findPublicProfile(UUID id) {
    return jdbc.sql(
            "SELECT p.id, p.business_name, p.description, p.city, p.address_line,"
                + " CASE WHEN p.location IS NULL THEN NULL"
                + "      ELSE ST_Y(p.location::geometry) END AS latitude,"
                + " CASE WHEN p.location IS NULL THEN NULL"
                + "      ELSE ST_X(p.location::geometry) END AS longitude,"
                + " (p.status = 'VERIFIED') AS verified, p.created_at,"
                + " (SELECT count(*)::int FROM provider_posts pp WHERE pp.provider_id = p.id)"
                + "   AS post_count,"
                + " (SELECT count(*)::int FROM provider_post_stars s"
                + "   JOIN provider_posts pp ON pp.id = s.post_id"
                + "   WHERE pp.provider_id = p.id) AS total_stars"
                + " FROM provider_profiles p WHERE p.id = :id")
        .param("id", id)
        .query((rs, rowNum) ->
            new ProviderPublicProfile(
                rs.getObject("id", UUID.class),
                rs.getString("business_name"),
                rs.getString("description"),
                rs.getString("city"),
                rs.getString("address_line"),
                rs.getObject("latitude", Double.class),
                rs.getObject("longitude", Double.class),
                rs.getBoolean("verified"),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getInt("post_count"),
                rs.getInt("total_stars")))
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
