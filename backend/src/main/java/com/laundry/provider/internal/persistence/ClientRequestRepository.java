package com.laundry.provider.internal.persistence;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Persists client laundry requests and provider quotes. */
@Repository
public class ClientRequestRepository {

  private static final RowMapper<ClientRequestRow> REQUEST_ROW_MAPPER =
      (rs, rowNum) ->
          new ClientRequestRow(
              rs.getObject("id", UUID.class),
              rs.getObject("client_user_id", UUID.class),
              rs.getString("service_code"),
              rs.getInt("item_count"),
              rs.getString("unit"),
              rs.getBigDecimal("budget_price"),
              rs.getString("budget_currency"),
              rs.getString("pickup_location"),
              rs.getObject("pickup_latitude", Double.class),
              rs.getObject("pickup_longitude", Double.class),
              rs.getObject("ready_by", OffsetDateTime.class),
              rs.getString("status"),
              rs.getObject("created_at", OffsetDateTime.class),
              rs.getObject("updated_at", OffsetDateTime.class),
              rs.getObject("distance_km", Double.class),
              rs.getInt("quote_count"),
              rs.getBoolean("quoted_by_me"));

  private static final RowMapper<ClientRequestQuoteRow> QUOTE_ROW_MAPPER =
      (rs, rowNum) ->
          new ClientRequestQuoteRow(
              rs.getObject("id", UUID.class),
              rs.getObject("request_id", UUID.class),
              rs.getObject("provider_user_id", UUID.class),
              rs.getString("provider_business_name"),
              rs.getString("provider_city"),
              rs.getBoolean("provider_verified"),
              rs.getBigDecimal("quoted_price"),
              rs.getString("quoted_currency"),
              rs.getBigDecimal("delivery_price"),
              rs.getString("delivery_currency"),
              rs.getString("note"),
              rs.getString("status"),
              rs.getObject("created_at", OffsetDateTime.class),
              rs.getObject("updated_at", OffsetDateTime.class));

  private final JdbcClient jdbc;

  public ClientRequestRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  private static String requestSelect(boolean hasViewer, boolean hasLocation) {
    String distance =
        hasLocation
            ? " ST_Distance(ST_MakePoint(cr.pickup_longitude, cr.pickup_latitude)::geography, ST_MakePoint(:viewerLng, :viewerLat)::geography) / 1000.0 AS distance_km"
            : " NULL::double precision AS distance_km";
    String quotedByMe =
        hasViewer
            ? " EXISTS (SELECT 1 FROM client_request_quotes q WHERE q.request_id = cr.id AND q.provider_user_id = :viewerId) AS quoted_by_me"
            : " FALSE AS quoted_by_me";
    return "SELECT cr.id, cr.client_user_id, cr.service_code, cr.item_count, cr.unit, cr.budget_price, cr.budget_currency,"
        + " cr.pickup_location, cr.pickup_latitude, cr.pickup_longitude, cr.ready_by, cr.status, cr.created_at, cr.updated_at,"
        + distance
        + ","
        + " (SELECT count(*)::int FROM client_request_quotes q WHERE q.request_id = cr.id) AS quote_count,"
        + quotedByMe
        + " FROM client_requests cr";
  }

  @Transactional
  public UUID createRequest(
      UUID clientUserId,
      String serviceCode,
      int itemCount,
      String unit,
      BigDecimal budgetPrice,
      String budgetCurrency,
      String pickupLocation,
      Double pickupLat,
      Double pickupLng,
      String readyBy) {
    return jdbc.sql(
            "INSERT INTO client_requests (client_user_id, service_code, item_count, unit, budget_price, budget_currency, pickup_location, pickup_latitude, pickup_longitude, ready_by)"
                + " VALUES (:clientUserId, :serviceCode, :itemCount, :unit, :budgetPrice, :budgetCurrency, :pickupLocation, :pickupLat, :pickupLng, :readyBy) RETURNING id")
        .param("clientUserId", clientUserId)
        .param("serviceCode", serviceCode)
        .param("itemCount", itemCount)
        .param("unit", unit)
        .param("budgetPrice", budgetPrice)
        .param("budgetCurrency", budgetCurrency)
        .param("pickupLocation", pickupLocation)
        .param("pickupLat", pickupLat)
        .param("pickupLng", pickupLng)
        .param("readyBy", readyBy)
        .query(UUID.class)
        .single();
  }

  @Transactional(readOnly = true)
  public List<ClientRequestRow> findOpenRequests(
      UUID viewerId, Double viewerLat, Double viewerLng, int limit, int offset) {
    boolean hasViewer = viewerId != null;
    boolean hasLocation = viewerLat != null && viewerLng != null;
    String sql =
        requestSelect(hasViewer, hasLocation)
            + " WHERE cr.status = 'OPEN'"
            + " ORDER BY distance_km ASC NULLS LAST, cr.created_at DESC"
            + " LIMIT :limit OFFSET :offset";
    var spec = jdbc.sql(sql).param("limit", limit).param("offset", offset);
    if (hasViewer) {
      spec = spec.param("viewerId", viewerId);
    }
    if (hasLocation) {
      spec = spec.param("viewerLat", viewerLat).param("viewerLng", viewerLng);
    }
    return spec.query(REQUEST_ROW_MAPPER).list();
  }

  @Transactional(readOnly = true)
  public List<ClientRequestRow> findClientRequests(UUID clientUserId) {
    String sql =
        requestSelect(false, false)
            + " WHERE cr.client_user_id = :clientUserId"
            + " ORDER BY cr.created_at DESC";
    return jdbc.sql(sql).param("clientUserId", clientUserId).query(REQUEST_ROW_MAPPER).list();
  }

  @Transactional(readOnly = true)
  public Optional<ClientRequestRow> findById(UUID requestId, UUID viewerId) {
    String sql = requestSelect(viewerId != null, false) + " WHERE cr.id = :requestId";
    var spec = jdbc.sql(sql).param("requestId", requestId);
    if (viewerId != null) {
      spec = spec.param("viewerId", viewerId);
    }
    return spec.query(REQUEST_ROW_MAPPER).optional();
  }

  @Transactional(readOnly = true)
  public List<ClientRequestQuoteRow> findQuotes(UUID requestId) {
    return jdbc.sql(
            "SELECT q.id, q.request_id, q.provider_user_id, p.business_name AS provider_business_name, p.city AS provider_city,"
                + " (p.status = 'VERIFIED') AS provider_verified, q.quoted_price, q.quoted_currency,"
                + " q.delivery_price, q.delivery_currency, q.note, q.status, q.created_at, q.updated_at"
                + " FROM client_request_quotes q JOIN provider_profiles p ON p.user_id = q.provider_user_id"
                + " WHERE q.request_id = :requestId ORDER BY q.created_at ASC")
        .param("requestId", requestId)
        .query(QUOTE_ROW_MAPPER)
        .list();
  }

  @Transactional
  public ClientRequestQuoteRow addQuote(
      UUID requestId,
      UUID providerUserId,
      BigDecimal quotedPrice,
      String quotedCurrency,
      BigDecimal deliveryPrice,
      String deliveryCurrency,
      String note) {
    return jdbc.sql(
            "INSERT INTO client_request_quotes (request_id, provider_user_id, quoted_price, quoted_currency, delivery_price, delivery_currency, note)"
                + " VALUES (:requestId, :providerUserId, :quotedPrice, :quotedCurrency, :deliveryPrice, :deliveryCurrency, :note)"
                + " RETURNING id, created_at, updated_at")
        .param("requestId", requestId)
        .param("providerUserId", providerUserId)
        .param("quotedPrice", quotedPrice)
        .param("quotedCurrency", quotedCurrency)
        .param("deliveryPrice", deliveryPrice)
        .param("deliveryCurrency", deliveryCurrency)
        .param("note", note)
        .query((rs, rowNum) ->
            new ClientRequestQuoteRow(
                rs.getObject("id", UUID.class),
                requestId,
                providerUserId,
                null,
                null,
                false,
                quotedPrice,
                quotedCurrency,
                deliveryPrice,
                deliveryCurrency,
                note,
                "PENDING",
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class)))
        .single();
  }

  @Transactional
  public void updateRequestStatus(UUID requestId, String status) {
    jdbc.sql(
            "UPDATE client_requests SET status = :status, updated_at = now(), version = version + 1 WHERE id = :requestId")
        .param("requestId", requestId)
        .param("status", status)
        .update();
  }

  @Transactional
  public void updateQuoteStatus(UUID quoteId, String status) {
    jdbc.sql(
            "UPDATE client_request_quotes SET status = :status, updated_at = now() WHERE id = :quoteId")
        .param("quoteId", quoteId)
        .param("status", status)
        .update();
  }

  @Transactional(readOnly = true)
  public Optional<ClientRequestQuoteRow> findQuoteById(UUID quoteId) {
    return jdbc.sql(
            "SELECT q.id, q.request_id, q.provider_user_id, p.business_name AS provider_business_name, p.city AS provider_city,"
                + " (p.status = 'VERIFIED') AS provider_verified, q.quoted_price, q.quoted_currency,"
                + " q.delivery_price, q.delivery_currency, q.note, q.status, q.created_at, q.updated_at"
                + " FROM client_request_quotes q JOIN provider_profiles p ON p.user_id = q.provider_user_id"
                + " WHERE q.id = :quoteId")
        .param("quoteId", quoteId)
        .query(QUOTE_ROW_MAPPER)
        .optional();
  }

  @Transactional(readOnly = true)
  public boolean existsQuote(UUID requestId, UUID providerUserId) {
    return jdbc.sql(
            "SELECT 1 FROM client_request_quotes WHERE request_id = :requestId AND provider_user_id = :providerUserId")
        .param("requestId", requestId)
        .param("providerUserId", providerUserId)
        .query((rs, rowNum) -> true)
        .optional()
        .isPresent();
  }

  @Transactional(readOnly = true)
  public Optional<ProviderDeliveryInfo> findProviderDelivery(UUID providerUserId) {
    return jdbc.sql(
            "SELECT delivery_included, delivery_price, delivery_currency FROM provider_profiles WHERE user_id = :providerUserId")
        .param("providerUserId", providerUserId)
        .query((rs, rowNum) ->
            new ProviderDeliveryInfo(
                rs.getBoolean("delivery_included"),
                rs.getObject("delivery_price", BigDecimal.class),
                rs.getString("delivery_currency")))
        .optional();
  }

  public record ProviderDeliveryInfo(
      boolean deliveryIncluded, BigDecimal deliveryPrice, String deliveryCurrency) {}
}
