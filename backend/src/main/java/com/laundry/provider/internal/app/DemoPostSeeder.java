package com.laundry.provider.internal.app;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import javax.imageio.ImageIO;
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
 * Seeds a handful of announcement posts (with service prices and one generated demo photo each) for
 * the five demo providers so the public feed and provider profile pages are populated on a fresh
 * local database. Idempotent: existing posts with the same provider and title are skipped.
 */
@Component
@Order(2)
public class DemoPostSeeder implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(DemoPostSeeder.class);

  private record DemoService(String code, String label, String price, String unit) {}

  private record DemoPost(
      String providerEmail,
      String title,
      String bio,
      String locationLabel,
      List<DemoService> services,
      int imageSeed,
      int hoursAgo) {}

  private static final List<DemoPost> DEMO_POSTS =
      List.of(
          new DemoPost(
              "provider@iclean.local",
              "Weekend express: wash & iron ready in 24h",
              "Dropped off your shirts before noon? Pick them up washed, pressed and folded the"
                  + " next day. Free pickup on orders over 150 MAD in Maarif this weekend.",
              "45 Boulevard Zerktouni, Maarif, Casablanca",
              List.of(
                  new DemoService("WASH_AND_IRON", "Wash & iron", "25.00", "PIECE"),
                  new DemoService("WASH_AND_FOLD", "Wash & fold", "18.00", "PIECE"),
                  new DemoService("DRY_CLEAN", "Dry cleaning", "80.00", "PIECE")),
              11,
              1),
          new DemoPost(
              "atlas@iclean.local",
              "Express pressing at Gauthier — ready in 24h",
              "Suits, coats and delicate pieces handled by our team in Gauthier. Same-day service"
                  + " available for drop-offs before 10am.",
              "12 Rue Jean Jaurès, Gauthier, Casablanca",
              List.of(
                  new DemoService("DRY_CLEAN", "Dry cleaning", "95.00", "PIECE"),
                  new DemoService("WASH_AND_IRON", "Wash & iron", "28.00", "PIECE")),
              22,
              5),
          new DemoPost(
              "ocean@iclean.local",
              "Wash by the kilo near the Corniche",
              "Bring your laundry in or book a pickup along Ain Diab. Modern machines, eco-friendly"
                  + " detergent and a bright, clean finish every time.",
              "Corniche Ain Diab, Route de l'Océan, Casablanca",
              List.of(
                  new DemoService("WASH_AND_FOLD", "Wash & fold", "15.00", "KG"),
                  new DemoService("WASH_AND_IRON", "Wash & iron", "25.00", "KG"),
                  new DemoService("IRONING_ONLY", "Ironing", "10.00", "PIECE")),
              33,
              12),
          new DemoPost(
              "rabat@iclean.local",
              "Free home pickup in Agdal this week",
              "We collect and deliver across Agdal at no extra charge for orders over 120 MAD."
                  + " Your clothes come back clean, pressed and ready for the week.",
              "8 Avenue Fal Ould Oumeir, Agdal, Rabat",
              List.of(
                  new DemoService("WASH_AND_FOLD", "Wash & fold", "20.00", "PIECE"),
                  new DemoService("DRY_CLEAN", "Dry cleaning", "75.00", "PIECE")),
              44,
              24),
          new DemoPost(
              "marrakech@iclean.local",
              "Bedding & household linen specialists",
              "Duvets, sheets, curtains and table linen cleaned with care in Guéliz. Prices by the"
                  + " kilo with a fresh, crisp finish.",
              "27 Avenue Mohammed V, Guéliz, Marrakech",
              List.of(
                  new DemoService("WASH_AND_FOLD", "Wash & fold", "16.00", "KG"),
                  new DemoService("DRY_CLEAN", "Dry cleaning", "85.00", "PIECE")),
              55,
              48),
          new DemoPost(
              "provider@iclean.local",
              "Mid-week refresh: 20% off ironing",
              "Shirts, trousers and dresses pressed while you wait. Book a pickup from your door"
                  + " and get 20% off ironing-only orders until Friday.",
              "45 Boulevard Zerktouni, Maarif, Casablanca",
              List.of(
                  new DemoService("IRONING_ONLY", "Ironing", "12.00", "PIECE"),
                  new DemoService("WASH_AND_FOLD", "Wash & fold", "18.00", "PIECE")),
              66,
              72));

  private final JdbcClient jdbc;
  private final boolean seedAccounts;

  public DemoPostSeeder(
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
    int created = 0;
    for (DemoPost demo : DEMO_POSTS) {
      Optional<UUID> providerId = findProviderId(demo.providerEmail());
      if (providerId.isEmpty()) {
        continue;
      }
      int existing =
          jdbc.sql(
                  "SELECT count(*)::int FROM provider_posts"
                      + " WHERE provider_id = :providerId AND title = :title")
              .param("providerId", providerId.get())
              .param("title", demo.title())
              .query(Integer.class)
              .single();
      if (existing > 0) {
        continue;
      }
      UUID postId =
          jdbc.sql(
                  "INSERT INTO provider_posts"
                      + " (provider_id, title, bio, location_label, created_at, updated_at)"
                      + " VALUES (:providerId, :title, :bio, :locationLabel,"
                      + " now() - make_interval(hours => :hoursAgo),"
                      + " now() - make_interval(hours => :hoursAgo))"
                      + " RETURNING id")
              .param("providerId", providerId.get())
              .param("title", demo.title())
              .param("bio", demo.bio())
              .param("locationLabel", demo.locationLabel())
              .param("hoursAgo", demo.hoursAgo())
              .query(UUID.class)
              .single();
      int order = 0;
      for (DemoService service : demo.services()) {
        jdbc.sql(
                "INSERT INTO provider_post_services"
                    + " (post_id, service_code, label, price, currency, unit, sort_order)"
                    + " VALUES (:postId, :serviceCode, :label, :price, 'MAD', :unit, :sortOrder)")
            .param("postId", postId)
            .param("serviceCode", service.code())
            .param("label", service.label())
            .param("price", new BigDecimal(service.price()))
            .param("unit", service.unit())
            .param("sortOrder", order++)
            .update();
      }
      byte[] image = generateDemoImage(demo.imageSeed());
      jdbc.sql(
              "INSERT INTO provider_post_images"
                  + " (post_id, content_type, byte_size, image_data, sort_order)"
                  + " VALUES (:postId, 'image/jpeg', :byteSize, :data, 0)")
          .param("postId", postId)
          .param("byteSize", image.length)
          .param("data", image)
          .update();
      created++;
    }
    if (created > 0) {
      log.info("Seeded {} demo provider posts", created);
    }
  }

  private Optional<UUID> findProviderId(String email) {
    return jdbc.sql(
            "SELECT p.id FROM provider_profiles p"
                + " JOIN identity_users u ON u.id = p.user_id"
                + " WHERE u.email = :email")
        .param("email", email)
        .query(UUID.class)
        .optional();
  }

  /** Creates an abstract 1200x800 JPEG (gradient, bubbles and wavy folds) without needing fonts. */
  private static byte[] generateDemoImage(int seed) {
    int width = 1200;
    int height = 800;
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      Random random = new Random(seed);
      float hue = (seed * 37 % 40) / 360f + 0.50f;
      Color start = Color.getHSBColor(hue, 0.72f, 0.28f);
      Color end = Color.getHSBColor(hue + 0.08f, 0.62f, 0.52f);
      g.setPaint(new GradientPaint(0, 0, start, width, height, end));
      g.fillRect(0, 0, width, height);

      // Soft translucent bubbles suggest soap suds / freshness.
      for (int i = 0; i < 22; i++) {
        int diameter = 40 + random.nextInt(210);
        int x = random.nextInt(width + 100) - diameter / 2;
        int y = random.nextInt(height + 100) - diameter / 2;
        g.setColor(new Color(255, 255, 255, 12 + random.nextInt(26)));
        g.fillOval(x, y, diameter, diameter);
        g.setColor(new Color(186, 230, 253, 45));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(x, y, diameter, diameter);
      }

      // Flowing white fold lines across the lower half.
      for (int line = 0; line < 4; line++) {
        int baseY = 480 + line * 62 + random.nextInt(18);
        Path2D path = new Path2D.Double();
        path.moveTo(-20, baseY);
        for (int x = 0; x <= width + 20; x += 40) {
          double y = baseY + Math.sin((x + seed * 17 + line * 55) / 85.0) * 24;
          path.lineTo(x, y);
        }
        g.setColor(new Color(224, 242, 254, 55 + line * 16));
        g.setStroke(new BasicStroke(16f - line * 2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
      }

      // Rounded "folded linen" blocks in the bottom-right corner.
      g.setColor(new Color(255, 255, 255, 36));
      for (int i = 0; i < 3; i++) {
        int bx = width - 360 + i * 26;
        int by = height - 260 + i * 46;
        g.fillRoundRect(bx, by, 300, 60, 30, 30);
      }

      // Subtle darkening vignette at the bottom.
      g.setPaint(
          new GradientPaint(
              0, height * 0.55f, new Color(0, 0, 0, 0), 0, height, new Color(0, 0, 0, 90)));
      g.fillRect(0, (int) (height * 0.55), width, height - (int) (height * 0.55));
    } finally {
      g.dispose();
    }
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(image, "jpg", out);
      return out.toByteArray();
    } catch (IOException exception) {
      throw new IllegalStateException("Could not generate demo post image", exception);
    }
  }
}
