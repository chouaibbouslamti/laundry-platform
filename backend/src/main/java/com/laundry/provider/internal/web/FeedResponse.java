package com.laundry.provider.internal.web;

import java.util.List;

/** One page of the public provider-post feed. */
public record FeedResponse(List<ProviderPostResponse> posts, boolean hasMore) {}
