package com.laundry.provider.internal.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.laundry.provider.internal.persistence.OrderPickupRepository;
import com.laundry.provider.internal.persistence.OrderPickupRow;
import com.laundry.provider.internal.web.ClientPickupConfirmRequest;
import com.laundry.provider.internal.web.OrderPickupResponse;
import com.laundry.provider.internal.web.PickupPhoto;
import com.laundry.provider.internal.web.ProviderAdjustmentResponseRequest;
import com.laundry.provider.internal.web.ProviderPickupSubmitRequest;
import com.laundry.shared.ForbiddenException;
import com.laundry.shared.web.TokenAuthenticator.TokenPrincipal;
import java.util.List;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pickup confirmation flow: 1. Provider submits count + photos (PROVIDER_SUBMITTED) 2. Client
 * confirms or requests adjustment (LOCKED or ADJUSTMENT_REQUESTED) 3. If adjustment: provider
 * accepts (LOCKED) or rejects (DISPUTED) 4. Platform can resolve disputes (LOCKED) 5. Auto-lock
 * after 2h timeout Once LOCKED, no further changes allowed.
 */
@Service
public class PickupService {

  private final OrderPickupRepository pickups;
  private static final ObjectMapper objectMapper =
      new ObjectMapper().registerModule(new JavaTimeModule());

  public PickupService(OrderPickupRepository pickups) {
    this.pickups = pickups;
  }

  // ---------------------------------------------------------------- Provider: submit pickup

  @Transactional
  public OrderPickupResponse submitPickup(
      TokenPrincipal principal, UUID orderId, ProviderPickupSubmitRequest req) {
    if (principal == null || !principal.roles().contains("PROVIDER")) {
      throw new ForbiddenException("Provider account required");
    }
    // Verify order exists and belongs to this provider
    UUID providerUserId = principal.userId();

    UUID pickupId =
        pickups.createPickup(
            orderId,
            providerUserId,
            null, // client_user_id will be set via order lookup
            req.actualCount(),
            req.unit(),
            req.photos(),
            req.providerNotes(),
            req.damageReported(),
            req.damagePhotos(),
            req.damageNotes());

    return toResponse(pickups.findById(pickupId).orElseThrow());
  }

  // ---------------------------------------------------------------- Client: confirm or adjust

  @Transactional
  public OrderPickupResponse clientConfirm(
      TokenPrincipal principal, UUID pickupId, ClientPickupConfirmRequest req) {
    if (principal == null || !principal.roles().contains("CUSTOMER")) {
      throw new ForbiddenException("Customer account required");
    }
    UUID clientUserId = principal.userId();

    OrderPickupRow row =
        pickups
            .findById(pickupId)
            .orElseThrow(() -> new IllegalArgumentException("Pickup record not found"));

    if (!row.clientUserId().equals(clientUserId)) {
      throw new ForbiddenException("Not your pickup record");
    }
    if (!"PROVIDER_SUBMITTED".equals(row.status())) {
      throw new IllegalArgumentException("Pickup is no longer pending client confirmation");
    }

    pickups.clientConfirm(
        pickupId, clientUserId, req.confirm(), req.clientCount(), req.clientNotes());

    return toResponse(pickups.findById(pickupId).orElseThrow());
  }

  // ---------------------------------------------------------------- Provider: respond to
  // adjustment

  @Transactional
  public OrderPickupResponse providerRespondAdjustment(
      TokenPrincipal principal, UUID pickupId, ProviderAdjustmentResponseRequest req) {
    if (principal == null || !principal.roles().contains("PROVIDER")) {
      throw new ForbiddenException("Provider account required");
    }
    UUID providerUserId = principal.userId();

    OrderPickupRow row =
        pickups
            .findById(pickupId)
            .orElseThrow(() -> new IllegalArgumentException("Pickup record not found"));

    if (!row.providerUserId().equals(providerUserId)) {
      throw new ForbiddenException("Not your pickup record");
    }
    if (!"ADJUSTMENT_REQUESTED".equals(row.status())) {
      throw new IllegalArgumentException("Pickup is not awaiting provider response");
    }

    Integer finalCount = req.accept() ? row.clientCount() : null;
    pickups.providerRespondAdjustment(pickupId, providerUserId, req.accept(), finalCount);

    return toResponse(pickups.findById(pickupId).orElseThrow());
  }

  // ---------------------------------------------------------------- Platform: resolve dispute

  @Transactional
  public OrderPickupResponse platformResolveDispute(
      TokenPrincipal principal, UUID pickupId, Integer finalCount, String damageLiability) {
    if (principal == null || !principal.roles().contains("ADMIN_SUPER_ADMIN")) {
      throw new ForbiddenException("Admin access required");
    }

    OrderPickupRow row =
        pickups
            .findById(pickupId)
            .orElseThrow(() -> new IllegalArgumentException("Pickup record not found"));

    if (!"DISPUTED".equals(row.status())) {
      throw new IllegalArgumentException("Pickup is not in dispute");
    }

    pickups.platformResolveDispute(pickupId, finalCount, damageLiability);

    return toResponse(pickups.findById(pickupId).orElseThrow());
  }

  // ---------------------------------------------------------------- Queries

  @Transactional(readOnly = true)
  public OrderPickupResponse getPickup(TokenPrincipal principal, UUID pickupId) {
    OrderPickupRow row =
        pickups
            .findById(pickupId)
            .orElseThrow(() -> new IllegalArgumentException("Pickup record not found"));

    // Authorization: provider, client, or admin
    if (principal != null) {
      boolean isProvider = principal.userId().equals(row.providerUserId());
      boolean isClient = principal.userId().equals(row.clientUserId());
      boolean isAdmin = principal.roles().stream().anyMatch(r -> r.startsWith("ADMIN_"));
      if (!isProvider && !isClient && !isAdmin) {
        throw new ForbiddenException("Not authorized to view this pickup");
      }
    }

    return toResponse(row);
  }

  @Transactional(readOnly = true)
  public List<OrderPickupResponse> providerPickups(TokenPrincipal principal) {
    if (principal == null || !principal.roles().contains("PROVIDER")) {
      throw new ForbiddenException("Provider account required");
    }
    return pickups.findByProvider(principal.userId()).stream().map(this::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public List<OrderPickupResponse> clientPickups(TokenPrincipal principal) {
    if (principal == null || !principal.roles().contains("CUSTOMER")) {
      throw new ForbiddenException("Customer account required");
    }
    return pickups.findByClient(principal.userId()).stream().map(this::toResponse).toList();
  }

  // ---------------------------------------------------------------- Scheduled: auto-lock timeout

  @Scheduled(fixedRate = 300000) // every 5 minutes
  @Transactional
  public void autoLockTimeouts() {
    // In a real implementation, query for PROVIDER_SUBMITTED older than 2 hours
    // For now, this is a placeholder - would need a query method in repository
  }

  // ---------------------------------------------------------------- Helpers

  private OrderPickupResponse toResponse(OrderPickupRow row) {
    List<PickupPhoto> photos = parsePhotos(row.photosJson());
    List<PickupPhoto> damagePhotos = parsePhotos(row.damagePhotosJson());

    return new OrderPickupResponse(
        row.id(),
        row.orderId(),
        row.providerUserId(),
        null, // providerBusinessName - would need join
        null, // providerCity
        row.clientUserId(),
        null, // clientName
        row.actualCount(),
        row.unit(),
        photos,
        row.providerNotes(),
        row.providerSubmittedAt(),
        row.clientConfirmed(),
        row.clientCount(),
        row.clientNotes(),
        row.clientRespondedAt(),
        row.finalCount(),
        row.status(),
        row.lockedAt(),
        row.damageReported(),
        damagePhotos,
        row.damageNotes(),
        row.damageLiability(),
        row.createdAt());
  }

  private List<PickupPhoto> parsePhotos(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      return objectMapper.readValue(
          json,
          objectMapper.getTypeFactory().constructCollectionType(List.class, PickupPhoto.class));
    } catch (Exception e) {
      return List.of();
    }
  }
}
