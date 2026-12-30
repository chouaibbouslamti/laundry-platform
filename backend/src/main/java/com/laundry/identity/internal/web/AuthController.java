package com.laundry.identity.internal.web;

import com.laundry.identity.UserRegistered;
import com.laundry.identity.internal.app.IdentityService;
import com.laundry.identity.internal.app.LaundryPasswordEncoder;
import com.laundry.identity.internal.app.PasswordValidator;
import com.laundry.identity.internal.app.TokenHasher;
import com.laundry.identity.internal.persistence.AddressRepository;
import com.laundry.identity.internal.persistence.UserRecord;
import com.laundry.identity.internal.persistence.UserRepository;
import com.laundry.shared.UnauthenticatedException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for authentication endpoints.
 *
 * <p>Provides login, register, current-user ("me") and logout using email+password authentication
 * and hashed Bearer session tokens.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private static final Set<String> ALL_ROLES =
      Set.of(
          "CUSTOMER",
          "PROVIDER",
          "ADMIN_SUPER_ADMIN",
          "ADMIN_VERIFIER",
          "ADMIN_SUPPORT",
          "ADMIN_FINANCE");

  /** Public self-registration is limited to clients and providers; admins are provisioned. */
  private static final Set<String> SELF_REGISTER_ROLES = Set.of("CUSTOMER", "PROVIDER");

  private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  private final UserRepository users;
  private final AddressRepository addresses;
  private final IdentityService identityService;
  private final ApplicationEventPublisher eventPublisher;

  public AuthController(
      UserRepository users,
      AddressRepository addresses,
      IdentityService identityService,
      ApplicationEventPublisher eventPublisher) {
    this.users = users;
    this.addresses = addresses;
    this.identityService = identityService;
    this.eventPublisher = eventPublisher;
  }

  /**
   * Register a new client or provider account with email, password, phone and address. Provider
   * accounts also require a business name; the provider module creates a DRAFT profile from the
   * {@link UserRegistered} event.
   */
  @PostMapping("/register")
  @Transactional
  public ResponseEntity<?> register(@RequestBody RegisterRequest request) {
    String role = request.role().trim().toUpperCase(Locale.ROOT);
    if (!ALL_ROLES.contains(role)) {
      return ResponseEntity.badRequest().body(new ErrorResponse("Invalid role"));
    }
    if (!SELF_REGISTER_ROLES.contains(role)) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
          .body(new ErrorResponse("Admin accounts are provisioned by the platform"));
    }

    String email = request.email().trim().toLowerCase(Locale.ROOT);
    if (!EMAIL_PATTERN.matcher(email).matches()) {
      return ResponseEntity.badRequest().body(new ErrorResponse("Enter a valid email address"));
    }

    String passwordError = PasswordValidator.getErrorMessage(request.password());
    if (passwordError != null) {
      return ResponseEntity.badRequest().body(new ErrorResponse(passwordError));
    }

    String displayName = request.displayName().trim();
    if (displayName.isEmpty()) {
      return ResponseEntity.badRequest().body(new ErrorResponse("Display name is required"));
    }

    String phone = request.phone() == null ? "" : request.phone().trim();
    if (phone.isEmpty()) {
      return ResponseEntity.badRequest().body(new ErrorResponse("Phone is required"));
    }

    String businessName = request.businessName() == null ? "" : request.businessName().trim();
    if ("PROVIDER".equals(role) && businessName.isEmpty()) {
      return ResponseEntity.badRequest().body(new ErrorResponse("Business name is required"));
    }

    Double latitude = request.latitude();
    Double longitude = request.longitude();
    if ("PROVIDER".equals(role)) {
      if (latitude == null
          || longitude == null
          || latitude < -90
          || latitude > 90
          || longitude < -180
          || longitude > 180) {
        return ResponseEntity.badRequest()
            .body(new ErrorResponse("Pick your business location on the map"));
      }
    } else {
      latitude = null;
      longitude = null;
    }

    if (users.findByEmail(email).isPresent()) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .body(new ErrorResponse("Email already registered"));
    }
    if (users.findByPhone(phone).isPresent()) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .body(new ErrorResponse("Phone number already registered"));
    }

    RegisterRequest.AddressDto address = request.address();
    String line1 = address.line1().trim();
    String city = address.city().trim();
    String label =
        address.label() == null || address.label().isBlank()
            ? ("PROVIDER".equals(role) ? "Business" : "Home")
            : address.label().trim();
    String countryCode =
        address.countryCode() == null || address.countryCode().isBlank()
            ? "MA"
            : address.countryCode().trim().toUpperCase(Locale.ROOT);
    if (countryCode.length() != 2) {
      return ResponseEntity.badRequest()
          .body(new ErrorResponse("Country code must be two letters"));
    }

    String passwordHash = LaundryPasswordEncoder.encode(request.password());
    UserRecord user = users.create(phone, email, displayName, passwordHash);
    users.assignRole(user.id(), role);
    addresses.create(
        user.id(),
        label,
        line1,
        address.line2(),
        address.district(),
        city,
        address.postalCode(),
        countryCode);

    eventPublisher.publishEvent(
        new UserRegistered(
            user.id(),
            role,
            displayName,
            phone,
            "PROVIDER".equals(role) ? businessName : null,
            city,
            line1,
            latitude,
            longitude));

    String sessionToken = UUID.randomUUID().toString();
    identityService.setSessionToken(user.id(), TokenHasher.hash(sessionToken));

    AuthResponse response =
        new AuthResponse(
            user.id(), user.email(), user.phone(), user.displayName(), List.of(role), sessionToken);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  /**
   * Login with email and password. Roles are resolved from the database (one account may hold
   * several roles).
   */
  @PostMapping("/login")
  @Transactional
  public ResponseEntity<?> login(@RequestBody LoginRequest request) {
    UserRecord user = users.findByEmail(request.email().trim()).orElse(null);
    if (user == null
        || !user.isActive()
        || user.passwordHash() == null
        || !LaundryPasswordEncoder.matches(request.password(), user.passwordHash())) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(new ErrorResponse("Invalid email or password"));
    }

    String sessionToken = UUID.randomUUID().toString();
    identityService.setSessionToken(user.id(), TokenHasher.hash(sessionToken));

    AuthResponse response =
        new AuthResponse(
            user.id(), user.email(), user.phone(), user.displayName(), user.roles(), sessionToken);
    return ResponseEntity.ok(response);
  }

  /** Returns the signed-in user resolved from the Bearer token. */
  @GetMapping("/me")
  @Transactional(readOnly = true)
  public UserResponse me() {
    UserRecord actor = identityService.currentActor();
    return new UserResponse(
        actor.id(), actor.email(), actor.phone(), actor.displayName(), actor.roles());
  }

  /** Logout by clearing the stored session token hash. */
  @PostMapping("/logout")
  @Transactional
  public ResponseEntity<?> logout() {
    try {
      UserRecord actor = identityService.currentActor();
      identityService.clearSessionToken(actor.id());
      return ResponseEntity.noContent().build();
    } catch (UnauthenticatedException e) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
  }

  /** Error response DTO. */
  private record ErrorResponse(String error) {}
}
