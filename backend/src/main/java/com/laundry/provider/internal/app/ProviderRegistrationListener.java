package com.laundry.provider.internal.app;

import com.laundry.identity.UserRegistered;
import com.laundry.provider.internal.persistence.ProviderRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Creates a DRAFT provider profile when a new account registers with the PROVIDER role. */
@Component
class ProviderRegistrationListener {

  private final ProviderRepository providers;

  ProviderRegistrationListener(ProviderRepository providers) {
    this.providers = providers;
  }

  @EventListener
  void onUserRegistered(UserRegistered event) {
    if (!"PROVIDER".equals(event.role())) {
      return;
    }
    if (event.latitude() == null || event.longitude() == null) {
      throw new IllegalArgumentException("Provider registration requires a map location");
    }
    providers.createDraftProfile(
        event.userId(),
        event.businessName(),
        event.phone(),
        event.city(),
        event.addressLine(),
        event.latitude(),
        event.longitude());
  }
}
