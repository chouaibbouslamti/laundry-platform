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
import org.springframework.web.bind.annotation.RestController;

/** Client endpoints for laundry requests. */
@RestController
@RequestMapping("/api/requests")
public class ClientRequestController {

  private final ClientRequestService requestService;

  public ClientRequestController(ClientRequestService requestService) {
    this.requestService = requestService;
  }

  @PostMapping
  public ResponseEntity<ClientRequestResponse> createRequest(
      Authentication authentication, @RequestBody ClientRequestWriteRequest req) {
    ClientRequestResponse created =
        requestService.createRequest(DashboardAuth.requirePrincipal(authentication), req);
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @GetMapping
  public List<ClientRequestResponse> myRequests(Authentication authentication) {
    return requestService.myRequests(DashboardAuth.requirePrincipal(authentication));
  }

  @GetMapping("/{requestId}")
  public ClientRequestResponse getRequest(
      Authentication authentication, @PathVariable UUID requestId) {
    UUID viewerId = DashboardAuth.viewerId(authentication);
    com.laundry.shared.web.TokenAuthenticator.TokenPrincipal principal =
        viewerId != null ? DashboardAuth.requirePrincipal(authentication) : null;
    return requestService.getRequest(principal, requestId);
  }

  @PostMapping("/{requestId}/quotes/{quoteId}/accept")
  public ClientRequestResponse acceptQuote(
      Authentication authentication, @PathVariable UUID requestId, @PathVariable UUID quoteId) {
    return requestService.acceptQuote(
        DashboardAuth.requirePrincipal(authentication), requestId, quoteId);
  }

  @PostMapping("/{requestId}/quotes/{quoteId}/decline")
  public ClientRequestResponse declineQuote(
      Authentication authentication, @PathVariable UUID requestId, @PathVariable UUID quoteId) {
    return requestService.declineQuote(
        DashboardAuth.requirePrincipal(authentication), requestId, quoteId);
  }
}
