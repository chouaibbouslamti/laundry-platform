package com.laundry.provider.internal.app;

import com.laundry.provider.internal.persistence.ProviderProfileRecord;
import com.laundry.provider.internal.persistence.ProviderRepository;
import com.laundry.shared.ForbiddenException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provider service implementing the public contract (Step 7): - createProfile(): create a new
 * provider profile in DRAFT status - requireVerification(): move profile from DRAFT →
 * PENDING_VERIFICATION - setListable(): mark profile as listable (requires VERIFIED status) -
 * getProfile(): retrieve a provider profile
 *
 * <p>All methods are transactional so the actor cannot change mid-request. Admin operations
 * (verification, listable) are protected by the web layer / Spring Security; this service assumes
 * the caller is authorized.
 */
@Service
public class ProviderService {

  private final ProviderRepository providers;

  public ProviderService(ProviderRepository providers) {
    this.providers = providers;
  }

  /** Create a new provider profile in DRAFT status. */
  @Transactional
  public ProviderProfileRecord createProfile(String businessName, String legalName, UUID userId) {
    return providers.createProfile(businessName, legalName, userId.toString());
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
    providers.updateStatusDirectly(profileId, "LISTABLE");
  }

  /** Retrieve a provider profile. */
  @Transactional(readOnly = true)
  public ProviderProfileRecord getProfile(UUID profileId) {
    return providers.findById(profileId).orElseThrow();
  }
}
