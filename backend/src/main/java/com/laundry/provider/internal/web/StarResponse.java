package com.laundry.provider.internal.web;

/** Result of marking/unmarking a post as Clean. */
public record StarResponse(boolean starred, int starCount) {}
