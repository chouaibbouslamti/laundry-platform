package com.laundry.shared.web;

import com.laundry.shared.ForbiddenException;
import com.laundry.shared.UnauthenticatedException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps module exceptions to the JSON error shape expected by the frontend ({@code {error}}). */
@RestControllerAdvice
public class ApiExceptionHandler {

  @ExceptionHandler(UnauthenticatedException.class)
  public ResponseEntity<ApiError> handleUnauthenticated(UnauthenticatedException ex) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiError(ex.getMessage()));
  }

  @ExceptionHandler(ForbiddenException.class)
  public ResponseEntity<ApiError> handleForbidden(ForbiddenException ex) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiError(ex.getMessage()));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException ex) {
    return ResponseEntity.badRequest().body(new ApiError(ex.getMessage()));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex) {
    return ResponseEntity.badRequest().body(new ApiError("Malformed request body"));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  public ResponseEntity<ApiError> handleDuplicate(DuplicateKeyException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(new ApiError("An account with these details already exists"));
  }

  /** JSON error response body. */
  public record ApiError(String error) {}
}
