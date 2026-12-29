package com.laundry.identity.internal.persistence;

import com.laundry.identity.internal.web.RegisterRequest.AddressDto;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Stores identity_addresses rows. */
@Repository
public class AddressRepository {

  private final JdbcClient jdbc;

  public AddressRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Insert a new address for a user. */
  @Transactional
  public UUID create(
      UUID userId,
      String label,
      String line1,
      String line2,
      String district,
      String city,
      String postalCode,
      String countryCode) {
    return jdbc.sql(
            "INSERT INTO identity_addresses (user_id, label, line1, line2, district, city, postal_code, country_code, is_default)"
                + " VALUES (:userId, :label, :line1, :line2, :district, :city, :postalCode, :countryCode, true)"
                + " RETURNING id")
        .param("userId", userId)
        .param("label", label)
        .param("line1", line1)
        .param("line2", line2)
        .param("district", district)
        .param("city", city)
        .param("postalCode", postalCode)
        .param("countryCode", countryCode)
        .query(UUID.class)
        .single();
  }

  /** Insert a new address from DTO. */
  @Transactional
  public UUID create(UUID userId, AddressDto address) {
    return create(
        userId,
        address.label(),
        address.line1(),
        address.line2(),
        address.district(),
        address.city(),
        address.postalCode(),
        address.countryCode());
  }
}
