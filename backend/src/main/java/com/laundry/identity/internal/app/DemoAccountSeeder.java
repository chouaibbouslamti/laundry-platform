package com.laundry.identity.internal.app;

import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds one demo account per role (client, provider and the four admin subroles) plus four extra
 * laundry providers so the client discovery page has listable providers across Moroccan cities.
 * Disable in production with {@code DEMO_SEED_ACCOUNTS=false}.
 */
@Component
@Order(1)
public class DemoAccountSeeder implements ApplicationRunner {

  public static final String DEMO_PASSWORD = "Iclean2026!";

  private static final Logger log = LoggerFactory.getLogger(DemoAccountSeeder.class);

  private record DemoAccount(String email, String phone, String displayName, String role) {}

  private record DemoOffering(String serviceCode, String garmentCode, String unit, String price) {}

  private record DemoProvider(
      String email,
      String businessName,
      String description,
      String city,
      String addressLine,
      double latitude,
      double longitude,
      List<DemoOffering> offerings) {}

  private static final List<DemoAccount> ACCOUNTS =
      List.of(
          new DemoAccount(
              "admin@iclean.local", "+212600000001", "Platform Admin", "ADMIN_SUPER_ADMIN"),
          new DemoAccount(
              "verifier@iclean.local", "+212600000002", "Verification Admin", "ADMIN_VERIFIER"),
          new DemoAccount(
              "support@iclean.local", "+212600000003", "Support Admin", "ADMIN_SUPPORT"),
          new DemoAccount(
              "finance@iclean.local", "+212600000004", "Finance Admin", "ADMIN_FINANCE"),
          new DemoAccount("client@iclean.local", "+212600000005", "Demo Client", "CUSTOMER"),
          new DemoAccount("provider@iclean.local", "+212600000006", "Demo Provider", "PROVIDER"),
          new DemoAccount(
              "atlas@iclean.local", "+212600000007", "Atlas Pressing Owner", "PROVIDER"),
          new DemoAccount("ocean@iclean.local", "+212600000008", "Ocean Wash Owner", "PROVIDER"),
          new DemoAccount("rabat@iclean.local", "+212600000009", "Rabat Clean Owner", "PROVIDER"),
          new DemoAccount(
              "marrakech@iclean.local", "+212600000010", "Marrakech Fresh Owner", "PROVIDER"));

  private static final List<DemoProvider> PROVIDERS =
      List.of(
          new DemoProvider(
              "provider@iclean.local",
              "Iclean Demo Lavage",
              "Pressing de quartier : lavage, repassage et nettoyage à sec avec collecte à"
                  + " domicile.",
              "Casablanca",
              "45 Boulevard Zerktouni, Maarif",
              33.5858,
              -7.6217,
              List.of(
                  new DemoOffering("WASH_AND_FOLD", "SHIRT", "PIECE", "18.00"),
                  new DemoOffering("WASH_AND_FOLD", "TROUSERS", "PIECE", "22.00"),
                  new DemoOffering("WASH_AND_IRON", "SHIRT", "PIECE", "25.00"),
                  new DemoOffering("IRONING_ONLY", "SHIRT", "PIECE", "12.00"),
                  new DemoOffering("DRY_CLEAN", "JACKET", "PIECE", "80.00"))),
          new DemoProvider(
              "atlas@iclean.local",
              "Atlas Pressing Gauthier",
              "Pressing express à Gauthier, service rapide en 24h.",
              "Casablanca",
              "12 Rue Jean Jaurès, Gauthier",
              33.5928,
              -7.6174,
              List.of(
                  new DemoOffering("WASH_AND_FOLD", "SHIRT", "PIECE", "20.00"),
                  new DemoOffering("WASH_AND_IRON", "TROUSERS", "PIECE", "28.00"),
                  new DemoOffering("IRONING_ONLY", "DRESS", "PIECE", "18.00"),
                  new DemoOffering("DRY_CLEAN", "COAT", "PIECE", "95.00"))),
          new DemoProvider(
              "ocean@iclean.local",
              "Ocean Wash Ain Diab",
              "Laverie moderne proche de la corniche, lavage au kilo.",
              "Casablanca",
              "Corniche Ain Diab, Route de l'Océan",
              33.5928,
              -7.6819,
              List.of(
                  new DemoOffering("WASH_AND_FOLD", "OTHER", "KG", "15.00"),
                  new DemoOffering("WASH_AND_IRON", "OTHER", "KG", "25.00"),
                  new DemoOffering("IRONING_ONLY", "SHIRT", "PIECE", "10.00"))),
          new DemoProvider(
              "rabat@iclean.local",
              "Rabat Clean Services",
              "Blanchisserie de quartier à Agdal avec livraison à domicile.",
              "Rabat",
              "8 Avenue Fal Ould Oumeir, Agdal",
              33.9986,
              -6.8498,
              List.of(
                  new DemoOffering("WASH_AND_FOLD", "SHIRT", "PIECE", "20.00"),
                  new DemoOffering("WASH_AND_FOLD", "BEDDING", "KG", "18.00"),
                  new DemoOffering("WASH_AND_IRON", "SHIRT", "PIECE", "26.00"),
                  new DemoOffering("DRY_CLEAN", "JACKET", "PIECE", "75.00"))),
          new DemoProvider(
              "marrakech@iclean.local",
              "Marrakech Fresh Laundry",
              "Pressing et laverie à Guéliz, spécialiste du linge de maison.",
              "Marrakech",
              "27 Avenue Mohammed V, Guéliz",
              31.6360,
              -8.0100,
              List.of(
                  new DemoOffering("WASH_AND_FOLD", "BEDDING", "KG", "16.00"),
                  new DemoOffering("WASH_AND_IRON", "SHIRT", "PIECE", "24.00"),
                  new DemoOffering("DRY_CLEAN", "DRESS", "PIECE", "85.00"))));

  private final JdbcClient jdbc;
  private final boolean seedAccounts;

  public DemoAccountSeeder(
      JdbcClient jdbc, @Value("${app.demo.seed-accounts:true}") boolean seedAccounts) {
    this.jdbc = jdbc;
    this.seedAccounts = seedAccounts;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (!seedAccounts) {
      return;
    }
    String passwordHash = LaundryPasswordEncoder.encode(DEMO_PASSWORD);
    int created = 0;
    for (DemoAccount account : ACCOUNTS) {
      UUID userId = findUserId(account.email());
      if (userId == null) {
        userId =
            jdbc.sql(
                    "INSERT INTO identity_users (phone, email, display_name, is_active,"
                        + " password_hash)"
                        + " VALUES (:phone, :email, :displayName, true, :passwordHash)"
                        + " RETURNING id")
                .param("phone", account.phone())
                .param("email", account.email())
                .param("displayName", account.displayName())
                .param("passwordHash", passwordHash)
                .query(UUID.class)
                .single();
        created++;
      }
      jdbc.sql(
              "INSERT INTO identity_user_roles (user_id, role, granted_at)"
                  + " VALUES (:userId, :role, now())"
                  + " ON CONFLICT (user_id, role) DO NOTHING")
          .param("userId", userId)
          .param("role", account.role())
          .update();

      if ("CUSTOMER".equals(account.role())) {
        seedClientAddress(userId);
      }
    }

    for (DemoProvider provider : PROVIDERS) {
      seedProvider(provider);
    }

    if (created > 0) {
      log.info(
          "Seeded {} demo account(s) with password '{}' (disable with DEMO_SEED_ACCOUNTS=false)",
          created,
          DEMO_PASSWORD);
    }
  }

  private UUID findUserId(String email) {
    return jdbc.sql("SELECT id FROM identity_users WHERE lower(email) = lower(:email)")
        .param("email", email)
        .query(UUID.class)
        .optional()
        .orElse(null);
  }

  private void seedClientAddress(UUID userId) {
    Integer addressCount =
        jdbc.sql("SELECT count(*) FROM identity_addresses WHERE user_id = :userId")
            .param("userId", userId)
            .query(Integer.class)
            .single();
    if (addressCount == 0) {
      jdbc.sql(
              "INSERT INTO identity_addresses"
                  + " (user_id, label, line1, district, city, postal_code, country_code,"
                  + "  is_default)"
                  + " VALUES (:userId, 'Home', '12 Rue des Fleurs', 'Maarif', 'Casablanca',"
                  + "  '20000', 'MA', true)")
          .param("userId", userId)
          .update();
    }
  }

  private void seedProvider(DemoProvider provider) {
    UUID userId = findUserId(provider.email());
    if (userId == null) {
      return;
    }
    String phone = phoneFor(provider.email());
    UUID profileId =
        jdbc.sql("SELECT id FROM provider_profiles WHERE user_id = :userId")
            .param("userId", userId)
            .query(UUID.class)
            .optional()
            .orElse(null);
    if (profileId == null) {
      profileId =
          jdbc.sql(
                  "INSERT INTO provider_profiles"
                      + " (user_id, business_name, description, phone, city, address_line,"
                      + "  location, status, is_listable)"
                      + " VALUES (:userId, :businessName, :description, :phone, :city,"
                      + "  :addressLine,"
                      + "  ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,"
                      + "  'VERIFIED', true)"
                      + " RETURNING id")
              .param("userId", userId)
              .param("businessName", provider.businessName())
              .param("description", provider.description())
              .param("phone", phone)
              .param("city", provider.city())
              .param("addressLine", provider.addressLine())
              .param("lng", provider.longitude())
              .param("lat", provider.latitude())
              .query(UUID.class)
              .single();
    } else {
      jdbc.sql(
              "UPDATE provider_profiles"
                  + " SET business_name = :businessName, description = :description,"
                  + "     phone = :phone, city = :city, address_line = :addressLine,"
                  + "     location = ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,"
                  + "     status = 'VERIFIED', is_listable = true,"
                  + "     version = version + 1, updated_at = now()"
                  + " WHERE id = :id")
          .param("businessName", provider.businessName())
          .param("description", provider.description())
          .param("phone", phone)
          .param("city", provider.city())
          .param("addressLine", provider.addressLine())
          .param("lng", provider.longitude())
          .param("lat", provider.latitude())
          .param("id", profileId)
          .update();
    }

    for (DemoOffering offering : provider.offerings()) {
      UUID serviceTypeId =
          jdbc.sql("SELECT id FROM provider_service_types WHERE code = :code")
              .param("code", offering.serviceCode())
              .query(UUID.class)
              .single();
      UUID garmentCategoryId =
          jdbc.sql("SELECT id FROM provider_garment_categories WHERE code = :code")
              .param("code", offering.garmentCode())
              .query(UUID.class)
              .single();
      jdbc.sql(
              "INSERT INTO provider_offerings"
                  + " (provider_id, garment_category_id, service_type_id, unit, base_price,"
                  + "  currency, active)"
                  + " VALUES (:providerId, :garmentCategoryId, :serviceTypeId, :unit,"
                  + "  CAST(:price AS numeric), 'MAD', true)"
                  + " ON CONFLICT (provider_id, garment_category_id, service_type_id)"
                  + " DO NOTHING")
          .param("providerId", profileId)
          .param("garmentCategoryId", garmentCategoryId)
          .param("serviceTypeId", serviceTypeId)
          .param("unit", offering.unit())
          .param("price", offering.price())
          .update();
    }
  }

  private String phoneFor(String email) {
    return ACCOUNTS.stream()
        .filter(account -> account.email().equals(email))
        .map(DemoAccount::phone)
        .findFirst()
        .orElse(null);
  }
}
