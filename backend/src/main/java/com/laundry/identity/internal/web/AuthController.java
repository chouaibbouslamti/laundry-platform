package com.laundry.identity.internal.web;

import com.laundry.identity.internal.app.IdentityService;
import com.laundry.identity.internal.app.LaundryPasswordEncoder;
import com.laundry.identity.internal.app.PasswordValidator;
import com.laundry.identity.internal.persistence.AddressRepository;
import com.laundry.identity.internal.persistence.UserRecord;
import com.laundry.identity.internal.persistence.UserRepository;
import com.laundry.shared.UnauthenticatedException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for authentication endpoints.
 *
 * <p>Provides login, register, and logout functionality using email+password authentication.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final UserRepository users;
  private final AddressRepository addresses;
  private final IdentityService identityService;

  public AuthController(
      UserRepository users, AddressRepository addresses, IdentityService identityService) {
    this.users = users;
    this.addresses = addresses;
    this.identityService = identityService;
  }

  /**
   * Register a new user with email, password, phone, and address.
   *
   * <p>Validates password strength, hashes the password, creates the user record, assigns the role,
   * creates the address, and returns a session token.
   */
  @PostMapping("/register")
  @Transactional
  public ResponseEntity<?> register(@RequestBody RegisterRequest request) {
    // Validate password strength
    String passwordError = PasswordValidator.getErrorMessage(request.password());
    if (passwordError != null) {
      return ResponseEntity.badRequest().body(new ErrorResponse(passwordError));
    }

    // Check if email already exists
    if (users.findByEmail(request.email()).isPresent()) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .body(new ErrorResponse("Email already registered"));
    }

    // Hash password
    String passwordHash = LaundryPasswordEncoder.encode(request.password());

    // Create user
    UserRecord user =
        users.create(request.phone(), request.email(), request.displayName(), passwordHash);

    // Assign role
    users.assignRole(user.id(), request.role());

    // Create address
    addresses.create(user.id(), request.address());

    // Generate session token
    String sessionToken = UUID.randomUUID().toString();
    identityService.setSessionToken(user.id(), sessionToken);

    // Return response
    AuthResponse response =
        new AuthResponse(
            user.id(), user.email(), user.displayName(), List.of(request.role()), sessionToken);
    return ResponseEntity.ok(response);
  }

  /**
   * Login with email and password.
   *
   * <p>Validates credentials, returns session token on success.
   */
  @PostMapping("/login")
  @Transactional
  public ResponseEntity<?> login(@RequestBody LoginRequest request) {
    // Find user by email
    UserRecord user = users.findByEmail(request.email()).orElse(null);
    if (user == null) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(new ErrorResponse("Invalid email or password"));
    }

    // Verify password
    if (!LaundryPasswordEncoder.matches(request.password(), user.passwordHash())) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(new ErrorResponse("Invalid email or password"));
    }

    // Generate session token
    String sessionToken = UUID.randomUUID().toString();
    identityService.setSessionToken(user.id(), sessionToken);

    // Return response
    AuthResponse response =
        new AuthResponse(user.id(), user.email(), user.displayName(), user.roles(), sessionToken);
    return ResponseEntity.ok(response);
  }

  /** Logout by clearing the session token. */
  @PostMapping("/logout")
  @Transactional
  public ResponseEntity<?> logout() {
    try {
      UserRecord actor = identityService.currentActor();
      identityService.clearSessionToken(actor.id());
      return ResponseEntity.ok().build();
    } catch (UnauthenticatedException e) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
  }

  /** Error response DTO. */
  private record ErrorResponse(String error) {}
}
