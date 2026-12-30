package com.laundry.provider.internal.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.laundry.provider.internal.web.PickupPhoto;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Persists order pickup records with photo evidence and mutual confirmation. */
@Repository
public class OrderPickupRepository {

  private static final ObjectMapper objectMapper =
      new ObjectMapper().registerModule(new JavaTimeModule());
  private static final RowMapper<OrderPickupRow> ROW_MAPPER =
      (rs, rowNum) ->
          new OrderPickupRow(
              rs.getObject("id", UUID.class),
              rs.getObject("order_id", UUID.class),
              rs.getObject("provider_user_id", UUID.class),
              rs.getObject("client_user_id", UUID.class),
              rs.getInt("actual_count"),
              rs.getString("unit"),
              rs.getString("photos"),
              rs.getString("provider_notes"),
              rs.getObject("provider_submitted_at", OffsetDateTime.class),
              rs.getBoolean("client_confirmed"),
              rs.getObject("client_count", Integer.class),
              rs.getString("client_notes"),
              rs.getObject("client_responded_at", OffsetDateTime.class),
              rs.getObject("final_count", Integer.class),
              rs.getString("status"),
              rs.getObject("locked_at", OffsetDateTime.class),
              rs.getBoolean("damage_reported"),
              rs.getString("damage_photos"),
              rs.getString("damage_notes"),
              rs.getString("damage_liability"),
              rs.getObject("created_at", OffsetDateTime.class));

  private final JdbcClient jdbc;

  public OrderPickupRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional
  public UUID createPickup(
      UUID orderId,
      UUID providerUserId,
      UUID clientUserId,
      int actualCount,
      String unit,
      List<PickupPhoto> photos,
      String providerNotes,
      boolean damageReported,
      List<PickupPhoto> damagePhotos,
      String damageNotes) {
    String photosJson;
    try {
      photosJson = objectMapper.writeValueAsString(photos);
    } catch (Exception e) {
      throw new IllegalArgumentException("Invalid photos format");
    }

    String damagePhotosJson = null;
    if (damagePhotos != null && !damagePhotos.isEmpty()) {
      try {
        damagePhotosJson = objectMapper.writeValueAsString(damagePhotos);
      } catch (Exception e) {
        throw new IllegalArgumentException("Invalid damage photos format");
      }
    }

    return jdbc.sql(
            "INSERT INTO order_pickups (order_id, provider_user_id, client_user_id, actual_count, unit, photos, provider_notes, damage_reported, damage_photos, damage_notes)"
                + " VALUES (:orderId, :providerUserId, :clientUserId, :actualCount, :unit, :photos::jsonb, :providerNotes, :damageReported, :damagePhotos::jsonb, :damageNotes) RETURNING id")
        .param("orderId", orderId)
        .param("providerUserId", providerUserId)
        .param("clientUserId", clientUserId)
        .param("actualCount", actualCount)
        .param("unit", unit)
        .param("photos", photosJson)
        .param("providerNotes", providerNotes)
        .param("damageReported", damageReported)
        .param("damagePhotos", damagePhotosJson)
        .param("damageNotes", damageNotes)
        .query(UUID.class)
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<OrderPickupRow> findByOrderId(UUID orderId) {
    return jdbc.sql("SELECT * FROM order_pickups WHERE order_id = :orderId")
        .param("orderId", orderId)
        .query(ROW_MAPPER)
        .optional();
  }

  @Transactional(readOnly = true)
  public Optional<OrderPickupRow> findById(UUID id) {
    return jdbc.sql("SELECT * FROM order_pickups WHERE id = :id")
        .param("id", id)
        .query(ROW_MAPPER)
        .optional();
  }

  @Transactional(readOnly = true)
  public List<OrderPickupRow> findByProvider(UUID providerUserId) {
    return jdbc.sql(
            "SELECT * FROM order_pickups WHERE provider_user_id = :providerUserId ORDER BY created_at DESC")
        .param("providerUserId", providerUserId)
        .query(ROW_MAPPER)
        .list();
  }

  @Transactional(readOnly = true)
  public List<OrderPickupRow> findByClient(UUID clientUserId) {
    return jdbc.sql(
            "SELECT * FROM order_pickups WHERE client_user_id = :clientUserId ORDER BY created_at DESC")
        .param("clientUserId", clientUserId)
        .query(ROW_MAPPER)
        .list();
  }

  @Transactional
  public void clientConfirm(
      UUID pickupId, UUID clientUserId, boolean confirm, Integer clientCount, String clientNotes) {
    OffsetDateTime now = OffsetDateTime.now(ZoneId.systemDefault());
    if (confirm) {
      jdbc.sql(
              "UPDATE order_pickups SET client_confirmed = true, client_count = :clientCount, client_notes = :clientNotes, client_responded_at = :now, final_count = :finalCount, status = 'LOCKED', locked_at = :now WHERE id = :pickupId AND client_user_id = :clientUserId AND status = 'PROVIDER_SUBMITTED'")
          .param("pickupId", pickupId)
          .param("clientUserId", clientUserId)
          .param("clientCount", clientCount)
          .param("clientNotes", clientNotes)
          .param("finalCount", clientCount)
          .param("now", now)
          .update();
    } else {
      jdbc.sql(
              "UPDATE order_pickups SET status = 'ADJUSTMENT_REQUESTED', client_count = :clientCount, client_notes = :clientNotes, client_responded_at = :now WHERE id = :pickupId AND client_user_id = :clientUserId AND status = 'PROVIDER_SUBMITTED'")
          .param("pickupId", pickupId)
          .param("clientUserId", clientUserId)
          .param("clientCount", clientCount)
          .param("clientNotes", clientNotes)
          .param("now", now)
          .update();
    }
  }

  @Transactional
  public void providerRespondAdjustment(
      UUID pickupId, UUID providerUserId, boolean accept, Integer clientCount) {
    if (accept) {
      jdbc.sql(
              "UPDATE order_pickups SET final_count = :clientCount, status = 'LOCKED', locked_at = now() WHERE id = :pickupId AND provider_user_id = :providerUserId AND status = 'ADJUSTMENT_REQUESTED'")
          .param("pickupId", pickupId)
          .param("providerUserId", providerUserId)
          .param("clientCount", clientCount)
          .update();
    } else {
      jdbc.sql(
              "UPDATE order_pickups SET status = 'DISPUTED' WHERE id = :pickupId AND provider_user_id = :providerUserId AND status = 'ADJUSTMENT_REQUESTED'")
          .param("pickupId", pickupId)
          .param("providerUserId", providerUserId)
          .update();
    }
  }

  @Transactional
  public void autoLockTimeout(UUID pickupId) {
    jdbc.sql(
            "UPDATE order_pickups SET final_count = actual_count, status = 'LOCKED', locked_at = now() WHERE id = :pickupId AND status = 'PROVIDER_SUBMITTED'")
        .param("pickupId", pickupId)
        .update();
  }

  @Transactional
  public void platformResolveDispute(UUID pickupId, Integer finalCount, String damageLiability) {
    jdbc.sql(
            "UPDATE order_pickups SET final_count = :finalCount, status = 'LOCKED', locked_at = now(), damage_liability = :damageLiability WHERE id = :pickupId AND status = 'DISPUTED'")
        .param("pickupId", pickupId)
        .param("finalCount", finalCount)
        .param("damageLiability", damageLiability)
        .update();
  }
}
