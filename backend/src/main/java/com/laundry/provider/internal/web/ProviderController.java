package com.laundry.provider.internal.web;

import com.laundry.provider.internal.app.ProviderService;
import com.laundry.provider.internal.persistence.ProviderOfferingSummary;
import com.laundry.provider.internal.persistence.ProviderSearchRow;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public discovery API for listable providers. Supports Indeed-style city search and proximity
 * search around a client's live location (PostGIS distance in kilometres).
 */
@RestController
@RequestMapping("/api/providers")
public class ProviderController {

  private final ProviderService providerService;

  public ProviderController(ProviderService providerService) {
    this.providerService = providerService;
  }

  @GetMapping
  public List<ProviderSummary> search(
      @RequestParam(required = false) String city,
      @RequestParam(required = false) Double lat,
      @RequestParam(required = false) Double lng,
      @RequestParam(required = false, defaultValue = "30") Double radiusKm,
      @RequestParam(required = false, defaultValue = "50") Integer limit) {
    String cityFilter = city == null || city.isBlank() ? null : city.trim();
    if ((lat == null) != (lng == null)) {
      throw new IllegalArgumentException("Both lat and lng are required together");
    }
    if (lat != null) {
      if (lat < -90 || lat > 90) {
        throw new IllegalArgumentException("Latitude must be between -90 and 90");
      }
      if (lng < -180 || lng > 180) {
        throw new IllegalArgumentException("Longitude must be between -180 and 180");
      }
    }
    if (radiusKm < 1 || radiusKm > 200) {
      throw new IllegalArgumentException("radiusKm must be between 1 and 200");
    }
    if (limit < 1 || limit > 200) {
      throw new IllegalArgumentException("limit must be between 1 and 200");
    }

    List<ProviderSearchRow> rows =
        providerService.searchListableProviders(cityFilter, lat, lng, radiusKm, limit);
    List<UUID> ids = rows.stream().map(ProviderSearchRow::id).toList();

    Map<UUID, List<ProviderOfferingSummary>> summaries =
        providerService.offeringSummaries(ids).stream()
            .collect(Collectors.groupingBy(ProviderOfferingSummary::providerId));

    return rows.stream()
        .map(row -> {
          List<ProviderOfferingSummary> offers = summaries.getOrDefault(row.id(), List.of());
          List<ProviderServiceSummary> services =
              offers.stream()
                  .map(offer ->
                      new ProviderServiceSummary(
                          offer.serviceCode(),
                          offer.serviceName(),
                          offer.startingPrice(),
                          offer.currency()))
                  .toList();
          BigDecimal startingPrice =
              offers.stream()
                  .map(ProviderOfferingSummary::startingPrice)
                  .min(BigDecimal::compareTo)
                  .orElse(null);
          String currency = offers.isEmpty() ? null : offers.get(0).currency();
          return new ProviderSummary(
              row.id(),
              row.businessName(),
              row.description(),
              row.city(),
              row.addressLine(),
              row.latitude(),
              row.longitude(),
              row.distanceKm(),
              services,
              startingPrice,
              currency);
        })
        .toList();
  }

  @GetMapping("/cities")
  public List<String> cities() {
    return providerService.listableCities();
  }
}
