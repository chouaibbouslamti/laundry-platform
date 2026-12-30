package com.laundry.provider.internal.app;

import com.laundry.provider.internal.persistence.ClientRequestQuoteRow;
import com.laundry.provider.internal.persistence.ClientRequestRepository;
import com.laundry.provider.internal.persistence.ClientRequestRow;
import com.laundry.provider.internal.web.ClientRequestResponse;
import com.laundry.provider.internal.web.ClientRequestWriteRequest;
import com.laundry.provider.internal.web.ProviderQuoteRequest;
import com.laundry.shared.ForbiddenException;
import com.laundry.shared.web.TokenAuthenticator.TokenPrincipal;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Client laundry requests and provider quotes. */
@Service
public class ClientRequestService {

  private final ClientRequestRepository requests;

  public ClientRequestService(ClientRequestRepository requests) {
    this.requests = requests;
  }

  // ---------------------------------------------------------------- Client endpoints

  @Transactional
  public ClientRequestResponse createRequest(
      TokenPrincipal principal, ClientRequestWriteRequest req) {
    if (principal == null || !principal.roles().contains("CUSTOMER")) {
      throw new ForbiddenException("Customer account required");
    }
    UUID requestId =
        requests.createRequest(
            principal.userId(),
            req.serviceCode(),
            req.itemCount(),
            req.unit(),
            req.budgetPrice(),
            req.budgetCurrency(),
            req.pickupLocation(),
            req.pickupLatitude(),
            req.pickupLongitude(),
            req.readyBy());
    return toResponse(requests.findById(requestId, principal.userId()).orElseThrow());
  }

  @Transactional(readOnly = true)
  public List<ClientRequestResponse> myRequests(TokenPrincipal principal) {
    if (principal == null || !principal.roles().contains("CUSTOMER")) {
      throw new ForbiddenException("Customer account required");
    }
    return requests.findClientRequests(principal.userId()).stream().map(this::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public ClientRequestResponse getRequest(TokenPrincipal principal, UUID requestId) {
    ClientRequestRow row =
        requests
            .findById(requestId, principal != null ? principal.userId() : null)
            .orElseThrow(() -> new IllegalArgumentException("Request not found"));
    boolean isOwner = principal != null && row.clientUserId().equals(principal.userId());
    boolean isProvider = principal != null && principal.roles().contains("PROVIDER");
    if (!isOwner && !isProvider) {
      throw new ForbiddenException("Not authorized to view this request");
    }
    return toResponse(row);
  }

  @Transactional
  public ClientRequestResponse acceptQuote(TokenPrincipal principal, UUID requestId, UUID quoteId) {
    if (principal == null || !principal.roles().contains("CUSTOMER")) {
      throw new ForbiddenException("Customer account required");
    }
    ClientRequestRow row =
        requests
            .findById(requestId, principal.userId())
            .orElseThrow(() -> new IllegalArgumentException("Request not found"));
    if (!row.clientUserId().equals(principal.userId())) {
      throw new ForbiddenException("Not your request");
    }
    if (!"OPEN".equals(row.status()) && !"QUOTED".equals(row.status())) {
      throw new IllegalArgumentException("Request is not open for quotes");
    }
    ClientRequestQuoteRow quote =
        requests
            .findQuoteById(quoteId)
            .orElseThrow(() -> new IllegalArgumentException("Quote not found"));
    if (!quote.requestId().equals(requestId)) {
      throw new IllegalArgumentException("Quote does not belong to this request");
    }
    if (!"PENDING".equals(quote.status())) {
      throw new IllegalArgumentException("Quote is no longer pending");
    }
    requests.updateQuoteStatus(quoteId, "ACCEPTED");
    requests.updateRequestStatus(requestId, "ACCEPTED");
    // Withdraw other pending quotes
    requests.findQuotes(requestId).stream()
        .filter(q -> "PENDING".equals(q.status()) && !q.id().equals(quoteId))
        .forEach(q -> requests.updateQuoteStatus(q.id(), "WITHDRAWN"));
    return toResponse(requests.findById(requestId, principal.userId()).orElseThrow());
  }

  @Transactional
  public ClientRequestResponse declineQuote(
      TokenPrincipal principal, UUID requestId, UUID quoteId) {
    if (principal == null || !principal.roles().contains("CUSTOMER")) {
      throw new ForbiddenException("Customer account required");
    }
    ClientRequestRow row =
        requests
            .findById(requestId, principal.userId())
            .orElseThrow(() -> new IllegalArgumentException("Request not found"));
    if (!row.clientUserId().equals(principal.userId())) {
      throw new ForbiddenException("Not your request");
    }
    ClientRequestQuoteRow quote =
        requests
            .findQuoteById(quoteId)
            .orElseThrow(() -> new IllegalArgumentException("Quote not found"));
    if (!quote.requestId().equals(requestId)) {
      throw new IllegalArgumentException("Quote does not belong to this request");
    }
    if (!"PENDING".equals(quote.status())) {
      throw new IllegalArgumentException("Quote is no longer pending");
    }
    requests.updateQuoteStatus(quoteId, "DECLINED");
    // Check if any pending quotes remain
    boolean hasPending =
        requests.findQuotes(requestId).stream().anyMatch(q -> "PENDING".equals(q.status()));
    if (!hasPending) {
      requests.updateRequestStatus(requestId, "OPEN");
    }
    return toResponse(requests.findById(requestId, principal.userId()).orElseThrow());
  }

  // ---------------------------------------------------------------- Provider endpoints

  @Transactional(readOnly = true)
  public List<ClientRequestResponse> nearbyOpenRequests(
      TokenPrincipal principal, Double lat, Double lng, int limit, int offset) {
    if (principal == null || !principal.roles().contains("PROVIDER")) {
      throw new ForbiddenException("Provider account required");
    }
    return requests.findOpenRequests(principal.userId(), lat, lng, limit, offset).stream()
        .map(this::toResponse)
        .toList();
  }

  @Transactional
  public ClientRequestResponse quoteRequest(
      TokenPrincipal principal, UUID requestId, ProviderQuoteRequest req) {
    if (principal == null || !principal.roles().contains("PROVIDER")) {
      throw new ForbiddenException("Provider account required");
    }
    ClientRequestRow row =
        requests
            .findById(requestId, principal.userId())
            .orElseThrow(() -> new IllegalArgumentException("Request not found"));
    if (!"OPEN".equals(row.status())) {
      throw new IllegalArgumentException("Request is no longer open for quotes");
    }
    if (requests.existsQuote(requestId, principal.userId())) {
      throw new IllegalArgumentException("You have already quoted this request");
    }
    // Get provider's delivery pricing
    var deliveryInfo =
        requests
            .findProviderDelivery(principal.userId())
            .orElse(new ClientRequestRepository.ProviderDeliveryInfo(false, null, "MAD"));
    BigDecimal deliveryPrice =
        deliveryInfo.deliveryIncluded() || deliveryInfo.deliveryPrice() == null
            ? BigDecimal.ZERO
            : deliveryInfo.deliveryPrice();
    String deliveryCurrency = deliveryInfo.deliveryCurrency();
    requests.addQuote(
        requestId,
        principal.userId(),
        req.quotedPrice(),
        req.quotedCurrency(),
        deliveryPrice,
        deliveryCurrency,
        req.note());
    requests.updateRequestStatus(requestId, "QUOTED");
    return toResponse(requests.findById(requestId, principal.userId()).orElseThrow());
  }

  // ---------------------------------------------------------------- Helpers

  private ClientRequestResponse toResponse(ClientRequestRow row) {
    List<ClientRequestQuoteRow> quotes = requests.findQuotes(row.id());
    List<ClientRequestResponse.ProviderQuoteResponse> quoteResponses =
        quotes.stream()
            .map(q ->
                new ClientRequestResponse.ProviderQuoteResponse(
                    q.id(),
                    q.providerUserId(),
                    q.providerBusinessName(),
                    q.providerCity(),
                    q.providerVerified(),
                    q.quotedPrice(),
                    q.quotedCurrency(),
                    q.deliveryPrice(),
                    q.deliveryCurrency(),
                    q.note(),
                    q.status(),
                    q.createdAt()))
            .toList();
    return new ClientRequestResponse(
        row.id(),
        row.serviceCode(),
        row.itemCount(),
        row.unit(),
        row.budgetPrice(),
        row.budgetCurrency(),
        row.pickupLocation(),
        row.pickupLatitude(),
        row.pickupLongitude(),
        row.readyBy(),
        row.status(),
        row.createdAt(),
        row.updatedAt(),
        row.distanceKm(),
        row.quoteCount(),
        quoteResponses);
  }
}
