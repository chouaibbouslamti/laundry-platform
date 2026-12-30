package com.laundry.provider.internal.persistence;

/** Raw image bytes and content type returned by the public image endpoint. */
public final class ProviderPostImageData {

  private final String contentType;
  private final byte[] data;

  public ProviderPostImageData(String contentType, byte[] data) {
    this.contentType = contentType;
    this.data = data;
  }

  public String contentType() {
    return contentType;
  }

  public byte[] data() {
    return data;
  }
}
