package com.laundry.provider.internal.web;

/** Client confirms pickup or requests adjustment. */
public record ClientPickupConfirmRequest(boolean confirm, Integer clientCount, String clientNotes) {

  public ClientPickupConfirmRequest {
    if (!confirm && clientCount == null) {
      throw new IllegalArgumentException("Client count required when not confirming");
    }
    if (clientCount != null && clientCount < 0) {
      throw new IllegalArgumentException("Client count cannot be negative");
    }
  }
}
