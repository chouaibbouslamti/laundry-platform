package com.laundry.provider.internal.web;

import com.laundry.provider.internal.app.ProviderPostService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Authenticated provider dashboard endpoints: own profile and post management. */
@RestController
@RequestMapping("/api/provider")
public class ProviderDashboardPostController {

  private final ProviderPostService postService;

  public ProviderDashboardPostController(ProviderPostService postService) {
    this.postService = postService;
  }

  @GetMapping("/profile")
  public ProviderOwnProfileResponse profile(Authentication authentication) {
    return postService.ownProfile(DashboardAuth.requirePrincipal(authentication));
  }

  @GetMapping("/posts")
  public List<ProviderPostResponse> myPosts(Authentication authentication) {
    return postService.myPosts(DashboardAuth.requirePrincipal(authentication));
  }

  @PostMapping(value = "/posts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ProviderPostResponse> create(
      Authentication authentication,
      @RequestPart("post") PostWriteRequest request,
      @RequestPart(value = "photos", required = false) List<MultipartFile> photos) {
    ProviderPostResponse created =
        postService.createPost(DashboardAuth.requirePrincipal(authentication), request, photos);
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PutMapping(value = "/posts/{postId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ProviderPostResponse update(
      Authentication authentication,
      @PathVariable UUID postId,
      @RequestPart("post") PostWriteRequest request,
      @RequestPart(value = "photos", required = false) List<MultipartFile> photos) {
    return postService.updatePost(
        DashboardAuth.requirePrincipal(authentication), postId, request, photos);
  }

  @DeleteMapping("/posts/{postId}")
  public ResponseEntity<Void> delete(Authentication authentication, @PathVariable UUID postId) {
    postService.deletePost(DashboardAuth.requirePrincipal(authentication), postId);
    return ResponseEntity.noContent().build();
  }
}
