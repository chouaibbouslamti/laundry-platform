package com.laundry.provider.internal.app;

import com.laundry.provider.internal.persistence.ProviderOfferingRecord;
import com.laundry.provider.internal.persistence.ProviderOfferingRepository;
import com.laundry.provider.internal.persistence.ProviderProfileRecord;
import com.laundry.provider.internal.persistence.ProviderRepository;
import com.laundry.shared.ForbiddenException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provider service implementing the public contract (Step 7): - createProfile(): create a new
 * provider profile in DRAFT status - requireVerification(): move profile from DRAFT →
 * PENDING_VERIFICATION - setListable(): mark profile as listable (requires VERIFIED status) -
 * getProfile(): retrieve a provider profile - findListableProviders(): find providers by city
 * (catalog search) - findOffering(): find a specific offering by provider + category + service
 *
 * <p>All methods are transactional so the actor cannot change mid-request.
 */
@Service
public class ProviderService {

  private final ProviderRepository providers;
  private final ProviderOfferingRepository offerings;

  public ProviderService(ProviderRepository providers, ProviderOfferingRepository offerings) {
    this.providers = providers;
    this.offerings = offerings;
  }

  /** Create a new provider profile in DRAFT status. */
  @Transactional
  public ProviderProfileRecord createProfile(
      String businessName, String legalName, String city, UUID userId) {
    return providers.createProfile(businessName, legalName, city, userId.toString());
  }

  /** Move profile from DRAFT → PENDING_VERIFICATION. */
  @Transactional
  public void requireVerification(UUID profileId) {
    providers.updateStatusDirectly(profileId, "PENDING_VERIFICATION");
  }

  /** Mark profile as listable (requires VERIFIED status first). */
  @Transactional
  public void setListable(UUID profileId) {
    var profile = providers.findById(profileId).orElseThrow();
    if (!profile.status().equals("VERIFIED")) {
      throw new ForbiddenException(
          "Profile status is " + profile.status() + ", cannot set listable");
    }
    providers.setListableDirectly(profileId, true);
  }

  /** Retrieve a provider profile. */
  @Transactional(readOnly = true)
  public ProviderProfileRecord getProfile(UUID profileId) {
    return providers.findById(profileId).orElseThrow();
  }

  /** Find providers by city that are listable (catalog search). */
  @Transactional(readOnly = true)
  public List<ProviderProfileRecord> findListableProviders(String city) {
    return providers.findListableProviders(city);
  }

  /** Remove the provider from the public catalog without changing its verification status. */
  @Transactional
  public void clearListable(UUID profileId) {
    providers.setListableDirectly(profileId, false);
  }

  /** Find a specific offering by provider + garment category + service type. */
  @Transactional(readOnly = true)
  public ProviderOfferingRecord findOffering(
      UUID providerId, UUID garmentCategoryId, UUID serviceTypeId) {
    return offerings
        .findByProviderAndCategoryAndService(providerId, garmentCategoryId, serviceTypeId)
        .orElseThrow();
  }
}
