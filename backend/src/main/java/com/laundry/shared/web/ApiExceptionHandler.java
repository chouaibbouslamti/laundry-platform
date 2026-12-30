package com.laundry.shared.web;

import com.laundry.shared.ForbiddenException;
import com.laundry.shared.UnauthenticatedException;
import java.util.NoSuchElementException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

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

  @ExceptionHandler(NoSuchElementException.class)
  public ResponseEntity<ApiError> handleNotFound(NoSuchElementException ex) {
    String message = ex.getMessage() == null ? "Not found" : ex.getMessage();
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError(message));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException ex) {
    return ResponseEntity.badRequest().body(new ApiError(ex.getMessage()));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex) {
    return ResponseEntity.badRequest().body(new ApiError("Malformed request body"));
  }

  @ExceptionHandler(MissingServletRequestPartException.class)
  public ResponseEntity<ApiError> handleMissingPart(MissingServletRequestPartException ex) {
    return ResponseEntity.badRequest().body(new ApiError("Post details are required"));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiError> handleUploadTooLarge(MaxUploadSizeExceededException ex) {
    return ResponseEntity.badRequest().body(new ApiError("Each photo must be 3 MB or smaller"));
  }

  @ExceptionHandler(MultipartException.class)
  public ResponseEntity<ApiError> handleMultipart(MultipartException ex) {
    return ResponseEntity.badRequest().body(new ApiError("Invalid photo upload"));
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
    return ResponseEntity.badRequest().body(new ApiError("Invalid identifier"));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  public ResponseEntity<ApiError> handleDuplicate(DuplicateKeyException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(new ApiError("An account with these details already exists"));
  }

  /** JSON error response body. */
  public record ApiError(String error) {}
}
