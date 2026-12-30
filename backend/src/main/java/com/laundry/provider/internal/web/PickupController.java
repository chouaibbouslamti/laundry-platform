package com.laundry.provider.internal.web;

import com.laundry.provider.internal.app.PickupService;
import com.laundry.shared.web.TokenAuthenticator.TokenPrincipal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Pickup confirmation endpoints. */
@RestController
@RequestMapping("/api/pickups")
public class PickupController {

  private final PickupService pickupService;

  public PickupController(PickupService pickupService) {
    this.pickupService = pickupService;
  }

  @PostMapping("/{orderId}")
  public ResponseEntity<OrderPickupResponse> submitPickup(
      Authentication authentication,
      @PathVariable UUID orderId,
      @RequestBody ProviderPickupSubmitRequest req) {
    OrderPickupResponse created =
        pickupService.submitPickup(DashboardAuth.requirePrincipal(authentication), orderId, req);
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PostMapping("/{pickupId}/confirm")
  public OrderPickupResponse clientConfirm(
      Authentication authentication,
      @PathVariable UUID pickupId,
      @RequestBody ClientPickupConfirmRequest req) {
    return pickupService.clientConfirm(
        DashboardAuth.requirePrincipal(authentication), pickupId, req);
  }

  @PostMapping("/{pickupId}/adjustment")
  public OrderPickupResponse providerRespondAdjustment(
      Authentication authentication,
      @PathVariable UUID pickupId,
      @RequestBody ProviderAdjustmentResponseRequest req) {
    return pickupService.providerRespondAdjustment(
        DashboardAuth.requirePrincipal(authentication), pickupId, req);
  }

  @PostMapping("/{pickupId}/dispute/resolve")
  public OrderPickupResponse platformResolveDispute(
      Authentication authentication,
      @PathVariable UUID pickupId,
      @RequestBody DisputeResolutionRequest req) {
    return pickupService.platformResolveDispute(
        DashboardAuth.requirePrincipal(authentication),
        pickupId,
        req.finalCount(),
        req.damageLiability());
  }

  @GetMapping("/{pickupId}")
  public OrderPickupResponse getPickup(Authentication authentication, @PathVariable UUID pickupId) {
    TokenPrincipal principal =
        DashboardAuth.viewerId(authentication) != null
            ? DashboardAuth.requirePrincipal(authentication)
            : null;
    return pickupService.getPickup(principal, pickupId);
  }

  @GetMapping
  public List<OrderPickupResponse> myPickups(Authentication authentication) {
    return pickupService.providerPickups(DashboardAuth.requirePrincipal(authentication));
  }

  @GetMapping("/client")
  public List<OrderPickupResponse> clientPickups(Authentication authentication) {
    return pickupService.clientPickups(DashboardAuth.requirePrincipal(authentication));
  }

  public record DisputeResolutionRequest(Integer finalCount, String damageLiability) {}
}
