package com.laundry.custody.internal.domain;

/** Commands that can move an inventory revision between {@link RevisionState}s. */
public enum RevisionCommand {
  /** The customer confirms the revision. */
  CONFIRM_CUSTOMER,
  /** The provider confirms the revision. */
  CONFIRM_PROVIDER,
  /**
   * A newer revision replaces this one (correction before lock). The new revision starts in {@code
   * RevisionState.OPEN}.
   */
  SUPERSEDE
}
