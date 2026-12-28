package com.laundry.provider.internal.persistence;

import com.laundry.shared.ConcurrentUpdateException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Stores provider_offerings rows. Every table row starts with the prefix provider_ (ADR 016). */
@Repository
public class ProviderOfferingRepository {

  private static final String COLUMNS =
      "id, provider_id, garment_category_id, service_type_id, unit, base_price, currency,"
          + " active, created_at, updated_at, version";

  private static final RowMapper<ProviderOfferingRecord> ROW_MAPPER =
      (rs, rowNum) ->
          new ProviderOfferingRecord(
              rs.getObject("id", UUID.class),
              rs.getObject("provider_id", UUID.class),
              rs.getObject("garment_category_id", UUID.class),
              rs.getObject("service_type_id", UUID.class),
              rs.getString("unit"),
              rs.getBigDecimal("base_price"),
              rs.getString("currency"),
              rs.getBoolean("active"),
              rs.getObject("created_at", OffsetDateTime.class),
              rs.getObject("updated_at", OffsetDateTime.class),
              rs.getLong("version"));

  private final JdbcClient jdbc;

  public ProviderOfferingRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Insert a new offering for a provider. */
  @Transactional
  public ProviderOfferingRecord createOffering(
      UUID providerId,
      UUID garmentCategoryId,
      UUID serviceTypeId,
      String unit,
      BigDecimal basePrice,
      String currency) {
    return jdbc.sql(
            "INSERT INTO provider_offerings (provider_id, garment_category_id, service_type_id,"
                + " unit, base_price, currency, active)"
                + " VALUES (:providerId, :garmentCategoryId, :serviceTypeId,"
                + " :unit, :basePrice, :currency, true)"
                + " RETURNING "
                + COLUMNS)
        .param("providerId", providerId)
        .param("garmentCategoryId", garmentCategoryId)
        .param("serviceTypeId", serviceTypeId)
        .param("unit", unit)
        .param("basePrice", basePrice)
        .param("currency", currency)
        .query(ROW_MAPPER)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<ProviderOfferingRecord> findById(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM provider_offerings WHERE id = :id")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  @Transactional(readOnly = true)
  public Optional<ProviderOfferingRecord> findByProviderAndCategoryAndService(
      UUID providerId, UUID garmentCategoryId, UUID serviceTypeId) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM provider_offerings"
                + " WHERE provider_id = :providerId"
                + " AND garment_category_id = :garmentCategoryId"
                + " AND service_type_id = :serviceTypeId")
        .param("providerId", providerId)
        .param("garmentCategoryId", garmentCategoryId)
        .param("serviceTypeId", serviceTypeId)
        .query(ROW_MAPPER)
        .optional();
  }

  @Transactional
  public ProviderOfferingRecord setActive(UUID id, boolean active, long expectedVersion) {
    int rows =
        jdbc.sql(
                "UPDATE provider_offerings"
                    + " SET active = :active, version = version + 1, updated_at = now()"
                    + " WHERE id = :id AND version = :expectedVersion")
            .param("id", id)
            .param("expectedVersion", expectedVersion)
            .param("active", active)
            .update();
    if (rows == 0) {
      throw new ConcurrentUpdateException(
          "Provider offering " + id + " changed or removed since version " + expectedVersion);
    }
    return findById(id).orElseThrow();
  }

  /** Convenience: direct active update without version check. */
  @Transactional
  public void setActiveDirectly(UUID id, boolean active) {
    jdbc.sql("UPDATE provider_offerings SET active = :active, updated_at = now() WHERE id = :id")
        .param("active", active)
        .param("id", id)
        .update();
  }
}
