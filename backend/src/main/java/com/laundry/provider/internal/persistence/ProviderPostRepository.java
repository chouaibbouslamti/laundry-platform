package com.laundry.provider.internal.persistence;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Persists provider posts, their service/price lines, photos, comments and Clean stars. */
@Repository
public class ProviderPostRepository {

  private static final RowMapper<ProviderPostRow> POST_ROW_MAPPER =
      (rs, rowNum) ->
          new ProviderPostRow(
              rs.getObject("id", UUID.class),
              rs.getObject("provider_id", UUID.class),
              rs.getString("provider_business_name"),
              rs.getString("provider_city"),
              rs.getString("provider_address_line"),
              rs.getBoolean("provider_verified"),
              rs.getString("title"),
              rs.getString("bio"),
              rs.getString("location_label"),
              rs.getBoolean("pickup"),
              rs.getInt("star_count"),
              rs.getInt("comment_count"),
              rs.getBoolean("starred_by_me"),
              rs.getObject("created_at", OffsetDateTime.class),
              rs.getObject("updated_at", OffsetDateTime.class));

  private static final RowMapper<ProviderPostCommentRecord> COMMENT_ROW_MAPPER =
      (rs, rowNum) ->
          new ProviderPostCommentRecord(
              rs.getObject("id", UUID.class),
              rs.getObject("post_id", UUID.class),
              rs.getObject("author_user_id", UUID.class),
              rs.getString("author_name"),
              rs.getString("author_role"),
              rs.getString("body"),
              rs.getObject("created_at", OffsetDateTime.class));

  private final JdbcClient jdbc;

  public ProviderPostRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  private static String postSelect(boolean hasViewer) {
    String starredByMe =
        hasViewer
            ? " EXISTS (SELECT 1 FROM provider_post_stars sv"
                + " WHERE sv.post_id = pp.id AND sv.user_id = :viewerId) AS starred_by_me"
            : " false AS starred_by_me";
    return "SELECT pp.id, pp.provider_id, p.business_name AS provider_business_name,"
        + " p.city AS provider_city, p.address_line AS provider_address_line,"
        + " (p.status = 'VERIFIED') AS provider_verified, pp.title, pp.bio,"
        + " pp.location_label, pp.pickup, pp.created_at, pp.updated_at,"
        + " (SELECT count(*)::int FROM provider_post_stars s"
        + "   WHERE s.post_id = pp.id) AS star_count,"
        + " (SELECT count(*)::int FROM provider_post_comments c"
        + "   WHERE c.post_id = pp.id) AS comment_count,"
        + starredByMe
        + " FROM provider_posts pp JOIN provider_profiles p ON p.id = pp.provider_id";
  }

  @Transactional(readOnly = true)
  public List<ProviderPostRow> findFeed(UUID viewerId, int limit, int offset) {
    String sql =
        postSelect(viewerId != null)
            + " ORDER BY pp.created_at DESC, pp.id DESC LIMIT :limit OFFSET :offset";
    var spec = jdbc.sql(sql).param("limit", limit).param("offset", offset);
    if (viewerId != null) {
      spec = spec.param("viewerId", viewerId);
    }
    return spec.query(POST_ROW_MAPPER).list();
  }

  @Transactional(readOnly = true)
  public List<ProviderPostRow> findByProvider(UUID providerId, UUID viewerId) {
    String sql =
        postSelect(viewerId != null)
            + " WHERE pp.provider_id = :providerId"
            + " ORDER BY pp.created_at DESC, pp.id DESC";
    var spec = jdbc.sql(sql).param("providerId", providerId);
    if (viewerId != null) {
      spec = spec.param("viewerId", viewerId);
    }
    return spec.query(POST_ROW_MAPPER).list();
  }

  @Transactional(readOnly = true)
  public Optional<ProviderPostRow> findRowById(UUID postId, UUID viewerId) {
    String sql = postSelect(viewerId != null) + " WHERE pp.id = :postId";
    var spec = jdbc.sql(sql).param("postId", postId);
    if (viewerId != null) {
      spec = spec.param("viewerId", viewerId);
    }
    return spec.query(POST_ROW_MAPPER).optional();
  }

  @Transactional(readOnly = true)
  public Optional<UUID> findPostOwnerUserId(UUID postId) {
    return jdbc.sql(
            "SELECT p.user_id FROM provider_posts pp"
                + " JOIN provider_profiles p ON p.id = pp.provider_id"
                + " WHERE pp.id = :postId")
        .param("postId", postId)
        .query(UUID.class)
        .optional();
  }

  @Transactional(readOnly = true)
  public Optional<PostOwnership> findPostOwnership(UUID postId) {
    return jdbc.sql(
            "SELECT pp.provider_id, p.user_id FROM provider_posts pp"
                + " JOIN provider_profiles p ON p.id = pp.provider_id"
                + " WHERE pp.id = :postId")
        .param("postId", postId)
        .query((rs, rowNum) ->
            new PostOwnership(
                rs.getObject("provider_id", UUID.class), rs.getObject("user_id", UUID.class)))
        .optional();
  }

  @Transactional
  public UUID createPost(
      UUID providerId, String title, String bio, String locationLabel, boolean pickup) {
    return jdbc.sql(
            "INSERT INTO provider_posts (provider_id, title, bio, location_label, pickup)"
                + " VALUES (:providerId, :title, :bio, :locationLabel, :pickup) RETURNING id")
        .param("providerId", providerId)
        .param("title", title)
        .param("bio", bio)
        .param("locationLabel", locationLabel)
        .param("pickup", pickup)
        .query(UUID.class)
        .single();
  }

  @Transactional
  public void updatePost(
      UUID postId,
      UUID providerId,
      String title,
      String bio,
      String locationLabel,
      boolean pickup) {
    jdbc.sql(
            "UPDATE provider_posts SET title = :title, bio = :bio,"
                + " location_label = :locationLabel, pickup = :pickup, updated_at = now(), version = version + 1"
                + " WHERE id = :postId AND provider_id = :providerId")
        .param("postId", postId)
        .param("providerId", providerId)
        .param("title", title)
        .param("bio", bio)
        .param("locationLabel", locationLabel)
        .param("pickup", pickup)
        .update();
  }

  @Transactional
  public void deletePost(UUID postId) {
    jdbc.sql("DELETE FROM provider_posts WHERE id = :postId").param("postId", postId).update();
  }

  @Transactional
  public void replaceServices(UUID postId, List<ProviderPostServiceDraft> services) {
    jdbc.sql("DELETE FROM provider_post_services WHERE post_id = :postId")
        .param("postId", postId)
        .update();
    for (ProviderPostServiceDraft service : services) {
      jdbc.sql(
              "INSERT INTO provider_post_services"
                  + " (post_id, service_code, label, price, currency, unit, sort_order)"
                  + " VALUES (:postId, :serviceCode, :label, :price, :currency, :unit,"
                  + " :sortOrder)")
          .param("postId", postId)
          .param("serviceCode", service.serviceCode())
          .param("label", service.label())
          .param("price", service.price())
          .param("currency", service.currency())
          .param("unit", service.unit())
          .param("sortOrder", service.sortOrder())
          .update();
    }
  }

  @Transactional(readOnly = true)
  public List<ProviderPostServiceItem> findServices(List<UUID> postIds) {
    if (postIds.isEmpty()) {
      return List.of();
    }
    StringBuilder placeholders = new StringBuilder();
    for (int i = 0; i < postIds.size(); i++) {
      if (i > 0) {
        placeholders.append(", ");
      }
      placeholders.append(":id").append(i);
    }
    String sql =
        "SELECT post_id, service_code, label, price, currency, unit"
            + " FROM provider_post_services WHERE post_id IN ("
            + placeholders
            + ") ORDER BY post_id, sort_order, id";
    var spec = jdbc.sql(sql);
    for (int i = 0; i < postIds.size(); i++) {
      spec = spec.param("id" + i, postIds.get(i));
    }
    return spec.query(
            (rs, rowNum) -> {
              String currency = rs.getString("currency");
              return new ProviderPostServiceItem(
                  rs.getObject("post_id", UUID.class),
                  rs.getString("service_code"),
                  rs.getString("label"),
                  rs.getBigDecimal("price"),
                  currency == null ? null : currency.trim(),
                  rs.getString("unit"));
            })
        .list();
  }

  @Transactional
  public UUID addImage(UUID postId, String contentType, byte[] data, int sortOrder) {
    return jdbc.sql(
            "INSERT INTO provider_post_images"
                + " (post_id, content_type, byte_size, image_data, sort_order)"
                + " VALUES (:postId, :contentType, :byteSize, :data, :sortOrder) RETURNING id")
        .param("postId", postId)
        .param("contentType", contentType)
        .param("byteSize", data.length)
        .param("data", data)
        .param("sortOrder", sortOrder)
        .query(UUID.class)
        .single();
  }

  @Transactional(readOnly = true)
  public List<ProviderPostImageMeta> findImages(List<UUID> postIds) {
    if (postIds.isEmpty()) {
      return List.of();
    }
    StringBuilder placeholders = new StringBuilder();
    for (int i = 0; i < postIds.size(); i++) {
      if (i > 0) {
        placeholders.append(", ");
      }
      placeholders.append(":id").append(i);
    }
    String sql =
        "SELECT id, post_id, content_type, byte_size, sort_order"
            + " FROM provider_post_images WHERE post_id IN ("
            + placeholders
            + ") ORDER BY post_id, sort_order, id";
    var spec = jdbc.sql(sql);
    for (int i = 0; i < postIds.size(); i++) {
      spec = spec.param("id" + i, postIds.get(i));
    }
    return spec.query((rs, rowNum) ->
            new ProviderPostImageMeta(
                rs.getObject("id", UUID.class),
                rs.getObject("post_id", UUID.class),
                rs.getString("content_type"),
                rs.getInt("byte_size"),
                rs.getInt("sort_order")))
        .list();
  }

  @Transactional(readOnly = true)
  public List<UUID> findImageIds(UUID postId) {
    return jdbc.sql(
            "SELECT id FROM provider_post_images WHERE post_id = :postId"
                + " ORDER BY sort_order, id")
        .param("postId", postId)
        .query(UUID.class)
        .list();
  }

  @Transactional(readOnly = true)
  public int countImages(UUID postId) {
    return jdbc.sql("SELECT count(*)::int FROM provider_post_images WHERE post_id = :postId")
        .param("postId", postId)
        .query(Integer.class)
        .single();
  }

  @Transactional
  public void deleteImage(UUID postId, UUID imageId) {
    jdbc.sql("DELETE FROM provider_post_images WHERE post_id = :postId AND id = :imageId")
        .param("postId", postId)
        .param("imageId", imageId)
        .update();
  }

  @Transactional
  public void updateImageOrder(UUID postId, UUID imageId, int sortOrder) {
    jdbc.sql(
            "UPDATE provider_post_images SET sort_order = :sortOrder"
                + " WHERE post_id = :postId AND id = :imageId")
        .param("postId", postId)
        .param("imageId", imageId)
        .param("sortOrder", sortOrder)
        .update();
  }

  @Transactional(readOnly = true)
  public Optional<ProviderPostImageData> findImage(UUID imageId) {
    return jdbc.sql("SELECT content_type, image_data FROM provider_post_images WHERE id = :imageId")
        .param("imageId", imageId)
        .query((rs, rowNum) ->
            new ProviderPostImageData(rs.getString("content_type"), rs.getBytes("image_data")))
        .optional();
  }

  @Transactional(readOnly = true)
  public List<ProviderPostCommentRecord> findComments(UUID postId) {
    return jdbc.sql(
            "SELECT id, post_id, author_user_id, author_name, author_role, body, created_at"
                + " FROM provider_post_comments WHERE post_id = :postId"
                + " ORDER BY created_at ASC, id ASC")
        .param("postId", postId)
        .query(COMMENT_ROW_MAPPER)
        .list();
  }

  @Transactional
  public ProviderPostCommentRecord addComment(
      UUID postId, UUID authorUserId, String authorName, String authorRole, String body) {
    return jdbc.sql(
            "INSERT INTO provider_post_comments"
                + " (post_id, author_user_id, author_name, author_role, body)"
                + " VALUES (:postId, :authorUserId, :authorName, :authorRole, :body)"
                + " RETURNING id, created_at")
        .param("postId", postId)
        .param("authorUserId", authorUserId)
        .param("authorName", authorName)
        .param("authorRole", authorRole)
        .param("body", body)
        .query((rs, rowNum) ->
            new ProviderPostCommentRecord(
                rs.getObject("id", UUID.class),
                postId,
                authorUserId,
                authorName,
                authorRole,
                body,
                rs.getObject("created_at", OffsetDateTime.class)))
        .single();
  }

  @Transactional(readOnly = true)
  public Optional<PostCommentOwnership> findCommentOwnership(UUID postId, UUID commentId) {
    return jdbc.sql(
            "SELECT c.author_user_id, p.user_id AS post_owner_user_id"
                + " FROM provider_post_comments c"
                + " JOIN provider_posts pp ON pp.id = c.post_id"
                + " JOIN provider_profiles p ON p.id = pp.provider_id"
                + " WHERE c.id = :commentId AND c.post_id = :postId")
        .param("commentId", commentId)
        .param("postId", postId)
        .query((rs, rowNum) ->
            new PostCommentOwnership(
                rs.getObject("author_user_id", UUID.class),
                rs.getObject("post_owner_user_id", UUID.class)))
        .optional();
  }

  @Transactional
  public void deleteComment(UUID postId, UUID commentId) {
    jdbc.sql("DELETE FROM provider_post_comments WHERE id = :commentId AND post_id = :postId")
        .param("commentId", commentId)
        .param("postId", postId)
        .update();
  }

  @Transactional
  public void addStar(UUID postId, UUID userId) {
    jdbc.sql(
            "INSERT INTO provider_post_stars (post_id, user_id)"
                + " VALUES (:postId, :userId) ON CONFLICT (post_id, user_id) DO NOTHING")
        .param("postId", postId)
        .param("userId", userId)
        .update();
  }

  @Transactional
  public void removeStar(UUID postId, UUID userId) {
    jdbc.sql("DELETE FROM provider_post_stars WHERE post_id = :postId AND user_id = :userId")
        .param("postId", postId)
        .param("userId", userId)
        .update();
  }

  @Transactional(readOnly = true)
  public int countStars(UUID postId) {
    return jdbc.sql("SELECT count(*)::int FROM provider_post_stars WHERE post_id = :postId")
        .param("postId", postId)
        .query(Integer.class)
        .single();
  }

  /** Utility used by tests/tools: reads all post ids for a provider (newest first). */
  @Transactional(readOnly = true)
  public List<UUID> findPostIdsByProvider(UUID providerId) {
    return new ArrayList<>(
        jdbc.sql(
                "SELECT id FROM provider_posts WHERE provider_id = :providerId"
                    + " ORDER BY created_at DESC, id DESC")
            .param("providerId", providerId)
            .query(UUID.class)
            .list());
  }
}
