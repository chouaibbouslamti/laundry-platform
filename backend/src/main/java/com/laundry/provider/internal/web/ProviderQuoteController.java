package com.laundry.provider.internal.web;

import com.laundry.provider.internal.app.ClientRequestService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Provider endpoints for quoting client requests. */
@RestController
@RequestMapping("/api/provider/requests")
public class ProviderQuoteController {

  private final ClientRequestService requestService;

  public ProviderQuoteController(ClientRequestService requestService) {
    this.requestService = requestService;
  }

  @GetMapping
  public List<ClientRequestResponse> nearbyOpenRequests(
      Authentication authentication,
      @RequestParam(required = false) Double lat,
      @RequestParam(required = false) Double lng,
      @RequestParam(required = false, defaultValue = "10") int limit,
      @RequestParam(required = false, defaultValue = "0") int offset) {
    if ((lat != null && lng == null) || (lat == null && lng != null)) {
      throw new IllegalArgumentException("Both lat and lng must be provided together");
    }
    if (limit < 1 || limit > 50) {
      throw new IllegalArgumentException("limit must be between 1 and 50");
    }
    if (offset < 0) {
      throw new IllegalArgumentException("offset must be 0 or greater");
    }
    return requestService.nearbyOpenRequests(
        DashboardAuth.requirePrincipal(authentication), lat, lng, limit, offset);
  }

  @PostMapping("/{requestId}/quote")
  public ResponseEntity<ClientRequestResponse> quoteRequest(
      Authentication authentication,
      @PathVariable UUID requestId,
      @RequestBody ProviderQuoteRequest req) {
    ClientRequestResponse response =
        requestService.quoteRequest(DashboardAuth.requirePrincipal(authentication), requestId, req);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }
}
