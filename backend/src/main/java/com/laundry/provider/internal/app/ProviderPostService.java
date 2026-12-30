package com.laundry.provider.internal.app;

import com.laundry.provider.internal.persistence.PostOwnership;
import com.laundry.provider.internal.persistence.ProviderOwnProfile;
import com.laundry.provider.internal.persistence.ProviderPostCommentRecord;
import com.laundry.provider.internal.persistence.ProviderPostImageData;
import com.laundry.provider.internal.persistence.ProviderPostImageMeta;
import com.laundry.provider.internal.persistence.ProviderPostRepository;
import com.laundry.provider.internal.persistence.ProviderPostRow;
import com.laundry.provider.internal.persistence.ProviderPostServiceDraft;
import com.laundry.provider.internal.persistence.ProviderPostServiceItem;
import com.laundry.provider.internal.persistence.ProviderRepository;
import com.laundry.provider.internal.web.CommentRequest;
import com.laundry.provider.internal.web.FeedResponse;
import com.laundry.provider.internal.web.PostCommentResponse;
import com.laundry.provider.internal.web.PostWriteRequest;
import com.laundry.provider.internal.web.ProviderOwnProfileResponse;
import com.laundry.provider.internal.web.ProviderPostResponse;
import com.laundry.provider.internal.web.ProviderPublicProfileResponse;
import com.laundry.provider.internal.web.StarResponse;
import com.laundry.shared.ForbiddenException;
import com.laundry.shared.UnauthenticatedException;
import com.laundry.shared.web.TokenAuthenticator.TokenPrincipal;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Provider announcements ("posts") with service prices, photos, comments and Clean stars. Any
 * provider profile can publish; the public feed marks posts from unverified providers as such.
 */
@Service
public class ProviderPostService {

  public static final int MAX_PHOTOS = 4;
  public static final int MAX_IMAGE_BYTES = 3 * 1024 * 1024;
  private static final int MAX_SERVICES = 10;
  private static final Set<String> SERVICE_CODES =
      Set.of("WASH_AND_FOLD", "WASH_AND_IRON", "DRY_CLEAN", "IRONING_ONLY");

  private final ProviderRepository providers;
  private final ProviderPostRepository posts;

  public ProviderPostService(ProviderRepository providers, ProviderPostRepository posts) {
    this.providers = providers;
    this.posts = posts;
  }

  // ---------------------------------------------------------------- provider dashboard

  @Transactional(readOnly = true)
  public ProviderOwnProfileResponse ownProfile(TokenPrincipal principal) {
    return toOwnResponse(requireProviderProfile(principal));
  }

  @Transactional(readOnly = true)
  public List<ProviderPostResponse> myPosts(TokenPrincipal principal) {
    ProviderOwnProfile profile = requireProviderProfile(principal);
    return toResponses(posts.findByProvider(profile.id(), principal.userId()));
  }

  @Transactional
  public ProviderPostResponse createPost(
      TokenPrincipal principal, PostWriteRequest request, List<MultipartFile> photos) {
    ProviderOwnProfile profile = requireProviderProfile(principal);
    ValidatedPost fields = validatePost(request, profile);
    List<ValidatedPhoto> validatedPhotos = validatePhotos(photos);
    if (validatedPhotos.size() > MAX_PHOTOS) {
      throw new IllegalArgumentException("You can add up to 4 photos");
    }
    UUID postId =
        posts.createPost(
            profile.id(), fields.title(), fields.bio(), fields.locationLabel(), fields.pickup());
    posts.replaceServices(postId, fields.services());
    int order = 0;
    for (ValidatedPhoto photo : validatedPhotos) {
      posts.addImage(postId, photo.contentType(), photo.data(), order++);
    }
    return loadResponse(postId, principal.userId());
  }

  @Transactional
  public ProviderPostResponse updatePost(
      TokenPrincipal principal, UUID postId, PostWriteRequest request, List<MultipartFile> photos) {
    ProviderOwnProfile profile = requireProviderProfile(principal);
    PostOwnership ownership = requireOwnedPost(principal, postId);
    ValidatedPost fields = validatePost(request, profile);
    List<ValidatedPhoto> newPhotos = validatePhotos(photos);

    List<UUID> existingIds = posts.findImageIds(postId);
    List<UUID> keepIds;
    if (request.keepImageIds() == null) {
      keepIds = existingIds;
    } else {
      keepIds = request.keepImageIds().stream().distinct().toList();
      if (!existingIds.containsAll(keepIds)) {
        throw new IllegalArgumentException("Invalid photo selection");
      }
    }
    if (keepIds.size() + newPhotos.size() > MAX_PHOTOS) {
      throw new IllegalArgumentException("You can add up to 4 photos");
    }

    posts.updatePost(
        postId,
        ownership.providerId(),
        fields.title(),
        fields.bio(),
        fields.locationLabel(),
        fields.pickup());
    posts.replaceServices(postId, fields.services());

    for (UUID existingId : existingIds) {
      if (!keepIds.contains(existingId)) {
        posts.deleteImage(postId, existingId);
      }
    }
    int order = 0;
    for (UUID keptId : keepIds) {
      posts.updateImageOrder(postId, keptId, order++);
    }
    for (ValidatedPhoto photo : newPhotos) {
      posts.addImage(postId, photo.contentType(), photo.data(), order++);
    }
    return loadResponse(postId, principal.userId());
  }

  @Transactional
  public void deletePost(TokenPrincipal principal, UUID postId) {
    requireProviderProfile(principal);
    requireOwnedPost(principal, postId);
    posts.deletePost(postId);
  }

  // ---------------------------------------------------------------- public feed & profile

  @Transactional(readOnly = true)
  public FeedResponse feed(UUID viewerId, int limit, int offset) {
    List<ProviderPostRow> rows = posts.findFeed(viewerId, limit + 1, offset);
    boolean hasMore = rows.size() > limit;
    if (hasMore) {
      rows = rows.subList(0, limit);
    }
    return new FeedResponse(toResponses(rows), hasMore);
  }

  @Transactional(readOnly = true)
  public ProviderPublicProfileResponse publicProfile(UUID providerId) {
    return providers
        .findPublicProfile(providerId)
        .map(ProviderPostService::toPublicResponse)
        .orElseThrow(() -> new NoSuchElementException("Provider not found"));
  }

  @Transactional(readOnly = true)
  public List<ProviderPostResponse> providerPosts(UUID providerId, UUID viewerId) {
    if (providers.findPublicProfile(providerId).isEmpty()) {
      throw new NoSuchElementException("Provider not found");
    }
    return toResponses(posts.findByProvider(providerId, viewerId));
  }

  @Transactional(readOnly = true)
  public ProviderPostImageData image(UUID imageId) {
    return posts
        .findImage(imageId)
        .orElseThrow(() -> new NoSuchElementException("Image not found"));
  }

  // ---------------------------------------------------------------- comments & Clean stars

  @Transactional(readOnly = true)
  public List<PostCommentResponse> comments(UUID postId, UUID viewerId) {
    UUID ownerUserId =
        posts
            .findPostOwnerUserId(postId)
            .orElseThrow(() -> new NoSuchElementException("Post not found"));
    return posts.findComments(postId).stream()
        .map(comment ->
            toCommentResponse(
                comment,
                viewerId != null
                    && (viewerId.equals(comment.authorUserId()) || viewerId.equals(ownerUserId))))
        .toList();
  }

  @Transactional
  public PostCommentResponse addComment(
      TokenPrincipal principal, UUID postId, CommentRequest request) {
    requirePostExists(postId);
    String body = request == null || request.body() == null ? "" : request.body().trim();
    if (body.isEmpty()) {
      throw new IllegalArgumentException("Comment cannot be empty");
    }
    if (body.length() > 500) {
      throw new IllegalArgumentException("Comment must be 500 characters or fewer");
    }
    ProviderPostCommentRecord saved =
        posts.addComment(
            postId,
            principal.userId(),
            principal.displayName(),
            commentRole(principal.roles()),
            body);
    return toCommentResponse(saved, true);
  }

  @Transactional
  public void deleteComment(TokenPrincipal principal, UUID postId, UUID commentId) {
    var ownership =
        posts
            .findCommentOwnership(postId, commentId)
            .orElseThrow(() -> new NoSuchElementException("Comment not found"));
    boolean isAuthor = principal.userId().equals(ownership.authorUserId());
    boolean isPostOwner = principal.userId().equals(ownership.postOwnerUserId());
    if (!isAuthor && !isPostOwner) {
      throw new ForbiddenException(
          "You can only delete your own comments or comments on your posts");
    }
    posts.deleteComment(postId, commentId);
  }

  @Transactional
  public StarResponse setStar(TokenPrincipal principal, UUID postId, boolean starred) {
    requirePostExists(postId);
    if (starred) {
      posts.addStar(postId, principal.userId());
    } else {
      posts.removeStar(postId, principal.userId());
    }
    return new StarResponse(starred, posts.countStars(postId));
  }

  // ---------------------------------------------------------------- helpers

  private ProviderOwnProfile requireProviderProfile(TokenPrincipal principal) {
    if (principal == null) {
      throw new UnauthenticatedException("Authentication required");
    }
    if (!principal.roles().contains("PROVIDER")) {
      throw new ForbiddenException("Provider account required");
    }
    return providers
        .findOwnProfileByUserId(principal.userId())
        .orElseThrow(() -> new NoSuchElementException("Provider profile not found"));
  }

  private void requirePostExists(UUID postId) {
    if (posts.findPostOwnerUserId(postId).isEmpty()) {
      throw new NoSuchElementException("Post not found");
    }
  }

  private PostOwnership requireOwnedPost(TokenPrincipal principal, UUID postId) {
    PostOwnership ownership =
        posts
            .findPostOwnership(postId)
            .orElseThrow(() -> new NoSuchElementException("Post not found"));
    if (!ownership.ownerUserId().equals(principal.userId())) {
      throw new ForbiddenException("You can only modify your own posts");
    }
    return ownership;
  }

  private record ValidatedPost(
      String title,
      String bio,
      String locationLabel,
      boolean pickup,
      List<ProviderPostServiceDraft> services) {}

  private static final class ValidatedPhoto {
    private final String contentType;
    private final byte[] data;

    private ValidatedPhoto(String contentType, byte[] data) {
      this.contentType = contentType;
      this.data = data;
    }

    private String contentType() {
      return contentType;
    }

    private byte[] data() {
      return data;
    }
  }

  private ValidatedPost validatePost(PostWriteRequest request, ProviderOwnProfile profile) {
    if (request == null) {
      throw new IllegalArgumentException("Post details are required");
    }
    String title = trimToEmpty(request.title());
    if (title.isEmpty()) {
      throw new IllegalArgumentException("Post title is required");
    }
    if (title.length() > 120) {
      throw new IllegalArgumentException("Post title must be 120 characters or fewer");
    }
    String bio = trimToEmpty(request.bio());
    if (bio.isEmpty()) {
      throw new IllegalArgumentException("Post bio is required");
    }
    if (bio.length() > 2000) {
      throw new IllegalArgumentException("Post bio must be 2000 characters or fewer");
    }
    String location = trimToEmpty(request.locationLabel());
    if (location.isEmpty()) {
      String address = trimToEmpty(profile.addressLine());
      location = address.isEmpty() ? profile.city() : address + ", " + profile.city();
    }
    if (location.length() > 200) {
      throw new IllegalArgumentException("Location must be 200 characters or fewer");
    }

    List<PostWriteRequest.PostServiceRequest> input = request.services();
    if (input == null || input.isEmpty()) {
      throw new IllegalArgumentException("Add at least one service and price");
    }
    if (input.size() > MAX_SERVICES) {
      throw new IllegalArgumentException("A post can list up to 10 services");
    }
    boolean pickup = Boolean.TRUE.equals(request.pickup());
    List<ProviderPostServiceDraft> services = new ArrayList<>();
    int order = 0;
    for (PostWriteRequest.PostServiceRequest line : input) {
      if (line == null) {
        throw new IllegalArgumentException("Invalid service line");
      }
      String code =
          line.serviceCode() == null || line.serviceCode().isBlank()
              ? null
              : line.serviceCode().trim().toUpperCase(Locale.ROOT);
      if (code != null && !SERVICE_CODES.contains(code)) {
        throw new IllegalArgumentException("Unknown service type");
      }
      String label = trimToEmpty(line.label());
      if (label.isEmpty()) {
        throw new IllegalArgumentException("Service name is required");
      }
      if (label.length() > 80) {
        throw new IllegalArgumentException("Service name must be 80 characters or fewer");
      }
      BigDecimal price = line.price();
      if (price == null || price.signum() < 0) {
        throw new IllegalArgumentException("Enter a valid price for each service");
      }
      if (price.compareTo(new BigDecimal("100000")) > 0) {
        throw new IllegalArgumentException("Price is too high");
      }
      price = price.setScale(2, RoundingMode.HALF_UP);
      String currency =
          line.currency() == null || line.currency().isBlank()
              ? "MAD"
              : line.currency().trim().toUpperCase(Locale.ROOT);
      if (!currency.matches("^[A-Z]{3}$")) {
        throw new IllegalArgumentException("Invalid currency");
      }
      String unit =
          line.unit() == null || line.unit().isBlank()
              ? "PIECE"
              : line.unit().trim().toUpperCase(Locale.ROOT);
      if (!unit.equals("PIECE") && !unit.equals("KG")) {
        throw new IllegalArgumentException("Unit must be PIECE or KG");
      }
      services.add(new ProviderPostServiceDraft(code, label, price, currency, unit, order++));
    }
    return new ValidatedPost(title, bio, location, pickup, services);
  }

  private List<ValidatedPhoto> validatePhotos(List<MultipartFile> photos) {
    if (photos == null || photos.isEmpty()) {
      return List.of();
    }
    if (photos.size() > MAX_PHOTOS) {
      throw new IllegalArgumentException("You can add up to 4 photos");
    }
    List<ValidatedPhoto> result = new ArrayList<>();
    for (MultipartFile file : photos) {
      if (file == null || file.isEmpty()) {
        continue;
      }
      if (file.getSize() > MAX_IMAGE_BYTES) {
        throw new IllegalArgumentException("Each photo must be 3 MB or smaller");
      }
      byte[] data;
      try {
        data = file.getBytes();
      } catch (IOException exception) {
        throw new IllegalArgumentException("Could not read photo upload");
      }
      if (data.length == 0) {
        continue;
      }
      if (data.length > MAX_IMAGE_BYTES) {
        throw new IllegalArgumentException("Each photo must be 3 MB or smaller");
      }
      String contentType = detectImageType(data);
      if (contentType == null) {
        throw new IllegalArgumentException("Photos must be JPEG, PNG or WebP images");
      }
      result.add(new ValidatedPhoto(contentType, data));
    }
    if (result.size() > MAX_PHOTOS) {
      throw new IllegalArgumentException("You can add up to 4 photos");
    }
    return List.copyOf(result);
  }

  private static String detectImageType(byte[] data) {
    if (data.length >= 3
        && (data[0] & 0xFF) == 0xFF
        && (data[1] & 0xFF) == 0xD8
        && (data[2] & 0xFF) == 0xFF) {
      return "image/jpeg";
    }
    if (data.length >= 8
        && (data[0] & 0xFF) == 0x89
        && data[1] == 0x50
        && data[2] == 0x4E
        && data[3] == 0x47
        && data[4] == 0x0D
        && data[5] == 0x0A
        && data[6] == 0x1A
        && data[7] == 0x0A) {
      return "image/png";
    }
    if (data.length >= 12
        && data[0] == 'R'
        && data[1] == 'I'
        && data[2] == 'F'
        && data[3] == 'F'
        && data[8] == 'W'
        && data[9] == 'E'
        && data[10] == 'B'
        && data[11] == 'P') {
      return "image/webp";
    }
    return null;
  }

  private ProviderPostResponse loadResponse(UUID postId, UUID viewerId) {
    ProviderPostRow row =
        posts
            .findRowById(postId, viewerId)
            .orElseThrow(() -> new NoSuchElementException("Post not found"));
    return toResponses(List.of(row)).getFirst();
  }

  private List<ProviderPostResponse> toResponses(List<ProviderPostRow> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    List<UUID> ids = rows.stream().map(ProviderPostRow::id).toList();
    Map<UUID, List<ProviderPostServiceItem>> servicesByPost =
        posts.findServices(ids).stream()
            .collect(Collectors.groupingBy(ProviderPostServiceItem::postId));
    Map<UUID, List<ProviderPostImageMeta>> imagesByPost =
        posts.findImages(ids).stream()
            .collect(Collectors.groupingBy(ProviderPostImageMeta::postId));

    return rows.stream()
        .map(row ->
            new ProviderPostResponse(
                row.id(),
                row.providerId(),
                row.providerBusinessName(),
                row.providerCity(),
                row.providerAddressLine(),
                row.providerVerified(),
                row.title(),
                row.bio(),
                row.locationLabel(),
                row.pickup(),
                servicesByPost.getOrDefault(row.id(), List.of()).stream()
                    .map(service ->
                        new ProviderPostResponse.ServiceItem(
                            service.serviceCode(),
                            service.label(),
                            service.price(),
                            service.currency(),
                            service.unit()))
                    .toList(),
                imagesByPost.getOrDefault(row.id(), List.of()).stream()
                    .map(image ->
                        new ProviderPostResponse.ImageItem(
                            image.id(),
                            "/api/posts/images/" + image.id(),
                            image.contentType(),
                            image.byteSize()))
                    .toList(),
                row.starCount(),
                row.commentCount(),
                row.starredByMe(),
                row.createdAt(),
                row.updatedAt()))
        .toList();
  }

  private static ProviderOwnProfileResponse toOwnResponse(ProviderOwnProfile profile) {
    return new ProviderOwnProfileResponse(
        profile.id(),
        profile.businessName(),
        profile.description(),
        profile.phone(),
        profile.city(),
        profile.addressLine(),
        profile.latitude(),
        profile.longitude(),
        profile.status(),
        profile.listable(),
        profile.verified(),
        profile.createdAt());
  }

  private static ProviderPublicProfileResponse toPublicResponse(
      com.laundry.provider.internal.persistence.ProviderPublicProfile profile) {
    return new ProviderPublicProfileResponse(
        profile.id(),
        profile.businessName(),
        profile.description(),
        profile.city(),
        profile.addressLine(),
        profile.latitude(),
        profile.longitude(),
        profile.verified(),
        profile.createdAt(),
        profile.postCount(),
        profile.totalStars());
  }

  private static PostCommentResponse toCommentResponse(
      ProviderPostCommentRecord comment, boolean canDelete) {
    return new PostCommentResponse(
        comment.id(),
        comment.postId(),
        comment.authorUserId(),
        comment.authorName(),
        comment.authorRole(),
        comment.body(),
        comment.createdAt(),
        canDelete);
  }

  private static String commentRole(List<String> roles) {
    if (roles.contains("PROVIDER")) {
      return "PROVIDER";
    }
    for (String role : roles) {
      if (role.startsWith("ADMIN_")) {
        return "ADMIN";
      }
    }
    return "CUSTOMER";
  }

  private static String trimToEmpty(String value) {
    return value == null ? "" : value.trim();
  }
}
