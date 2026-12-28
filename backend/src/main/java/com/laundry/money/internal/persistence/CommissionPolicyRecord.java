package com.laundry.money.internal.persistence;

import com.laundry.money.internal.domain.CommissionPolicy;
import java.util.Objects;
import java.util.UUID;

/** A commission policy row: its database id (used by snapshot foreign keys) and pure value. */
public record CommissionPolicyRecord(UUID id, CommissionPolicy policy) {

  public CommissionPolicyRecord {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(policy, "policy");
  }
}
