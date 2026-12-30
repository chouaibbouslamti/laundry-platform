package com.laundry.provider.internal.web;

import com.laundry.provider.internal.app.ProviderPostService;
import com.laundry.provider.internal.persistence.ProviderPostImageData;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public feed, public provider profile/posts, post photos, comments and Clean stars. Reading is
 * open to guests; writing comments/stars requires a signed-in account.
 */
@RestController
public class ProviderPostPublicController {

  private final ProviderPostService postService;

  public ProviderPostPublicController(ProviderPostService postService) {
    this.postService = postService;
  }

  @GetMapping("/api/feed")
  public FeedResponse feed(
      Authentication authentication,
      @RequestParam(required = false, defaultValue = "20") Integer limit,
      @RequestParam(required = false, defaultValue = "0") Integer offset) {
    if (limit < 1 || limit > 50) {
      throw new IllegalArgumentException("limit must be between 1 and 50");
    }
    if (offset < 0) {
      throw new IllegalArgumentException("offset must be 0 or greater");
    }
    return postService.feed(DashboardAuth.viewerId(authentication), limit, offset);
  }

  @GetMapping("/api/providers/{providerId}")
  public ProviderPublicProfileResponse providerProfile(@PathVariable UUID providerId) {
    return postService.publicProfile(providerId);
  }

  @GetMapping("/api/providers/{providerId}/posts")
  public List<ProviderPostResponse> providerPosts(
      Authentication authentication, @PathVariable UUID providerId) {
    return postService.providerPosts(providerId, DashboardAuth.viewerId(authentication));
  }

  @GetMapping("/api/posts/images/{imageId}")
  public ResponseEntity<byte[]> image(@PathVariable UUID imageId) {
    ProviderPostImageData image = postService.image(imageId);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(image.contentType()))
        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic())
        .body(image.data());
  }

  @GetMapping("/api/posts/{postId}/comments")
  public List<PostCommentResponse> comments(
      Authentication authentication, @PathVariable UUID postId) {
    return postService.comments(postId, DashboardAuth.viewerId(authentication));
  }

  @PostMapping("/api/posts/{postId}/comments")
  public ResponseEntity<PostCommentResponse> addComment(
      Authentication authentication,
      @PathVariable UUID postId,
      @RequestBody CommentRequest request) {
    PostCommentResponse created =
        postService.addComment(DashboardAuth.requirePrincipal(authentication), postId, request);
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @DeleteMapping("/api/posts/{postId}/comments/{commentId}")
  public ResponseEntity<Void> deleteComment(
      Authentication authentication, @PathVariable UUID postId, @PathVariable UUID commentId) {
    postService.deleteComment(DashboardAuth.requirePrincipal(authentication), postId, commentId);
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/api/posts/{postId}/star")
  public StarResponse star(Authentication authentication, @PathVariable UUID postId) {
    return postService.setStar(DashboardAuth.requirePrincipal(authentication), postId, true);
  }

  @DeleteMapping("/api/posts/{postId}/star")
  public StarResponse unstar(Authentication authentication, @PathVariable UUID postId) {
    return postService.setStar(DashboardAuth.requirePrincipal(authentication), postId, false);
  }
}
