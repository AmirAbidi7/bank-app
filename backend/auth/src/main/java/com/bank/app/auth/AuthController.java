package com.bank.app.auth;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

import java.util.Arrays;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bank.app.auth.dto.AuthResponse;
import com.bank.app.auth.dto.LoginRequest;
import com.bank.app.auth.dto.RegisterRequest;
import com.bank.app.auth.dto.UserEmailResponse;
import com.bank.app.auth.service.RefreshTokenService;
import com.bank.app.auth.service.UserService;

@RestController
@RequestMapping("/api/auth")
@AllArgsConstructor
public class AuthController {

  private final UserService userService;
  private final RefreshTokenService refreshTokenService;

  private static final int REFRESH_TOKEN_MAX_AGE = 7 * 24 * 60 * 60;

  @PostMapping("/register")
  public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
      HttpServletResponse httpResponse) {
    var authResponse = userService.register(request);
    setRefreshTokenCookie(httpResponse, authResponse.refreshToken());
    var body = new AuthResponse(
        authResponse.userId(), authResponse.email(),
        authResponse.firstName(), authResponse.lastName(),
        authResponse.roles(),
        authResponse.accessToken(), null, authResponse.expiresIn());
    return ResponseEntity.status(HttpStatus.CREATED).body(body);
  }

  @PostMapping("/login")
  public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
      HttpServletResponse httpResponse) {
    var authResponse = userService.login(request);
    setRefreshTokenCookie(httpResponse, authResponse.refreshToken());
    var body = new AuthResponse(
        authResponse.userId(), authResponse.email(),
        authResponse.firstName(), authResponse.lastName(),
        authResponse.roles(),
        authResponse.accessToken(), null, authResponse.expiresIn());
    return ResponseEntity.ok(body);
  }

  @PostMapping("/refresh")
  public ResponseEntity<AuthResponse> refresh(HttpServletRequest request,
      HttpServletResponse httpResponse) {
    var cookies = request.getCookies();
    if (cookies == null) {
      throw new IllegalArgumentException("No refresh token cookie");
    }
    var refreshToken = Arrays.stream(cookies)
        .filter(c -> "refresh_token".equals(c.getName()))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("No refresh token cookie"))
        .getValue();
    var authResponse = refreshTokenService.refresh(refreshToken);
    setRefreshTokenCookie(httpResponse, authResponse.refreshToken());
    var body = new AuthResponse(
        authResponse.userId(), authResponse.email(),
        authResponse.firstName(), authResponse.lastName(),
        authResponse.roles(),
        authResponse.accessToken(), null, authResponse.expiresIn());
    return ResponseEntity.ok(body);
  }

  @GetMapping("/internal/users/{userId}/email")
  public ResponseEntity<UserEmailResponse> getUserEmail(@PathVariable UUID userId) {
    var response = userService.getUserEmail(userId);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(HttpServletRequest request,
      HttpServletResponse httpResponse) {
    var cookies = request.getCookies();
    if (cookies != null) {
      Arrays.stream(cookies)
          .filter(c -> "refresh_token".equals(c.getName()))
          .findFirst()
          .ifPresent(c -> refreshTokenService.revokeToken(c.getValue()));
    }
    var clearCookie = new Cookie("refresh_token", null);
    clearCookie.setPath("/api/auth");
    clearCookie.setHttpOnly(true);
    clearCookie.setMaxAge(0);
    httpResponse.addCookie(clearCookie);
    return ResponseEntity.noContent().build();
  }

  private void setRefreshTokenCookie(HttpServletResponse response, String token) {
    var cookie = ResponseCookie.from("refresh_token", token)
        .httpOnly(true)
        .path("/api/auth")
        .maxAge(REFRESH_TOKEN_MAX_AGE)
        .sameSite("Lax")
        .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<String> handleBadRequest(IllegalArgumentException e) {
    return ResponseEntity.badRequest().body(e.getMessage());
  }

  @ExceptionHandler(IllegalStateException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  public ResponseEntity<String> handleForbidden(IllegalStateException e) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
  }
}
