package com.laundry.custody.internal.domain;

/**
 * The two sides of custody that confirm an inventory revision.
 *
 * <p>Confirming as {@link #CUSTOMER} maps to {@code RevisionCommand.CONFIRM_CUSTOMER} and {@link
 * #PROVIDER} maps to {@code CONFIRM_PROVIDER}; the database stores the same two names in {@code
 * custody_confirmations.party}.
 */
public enum Party {
  /** The customer who handed over the items. */
  CUSTOMER,
  /** The laundry provider who holds the items. */
  PROVIDER
}
