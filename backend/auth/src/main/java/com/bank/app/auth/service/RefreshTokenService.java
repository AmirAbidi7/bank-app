package com.bank.app.auth.service;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bank.app.auth.dto.AuthResponse;
import com.bank.app.auth.entity.RefreshToken;
import com.bank.app.auth.entity.User;
import com.bank.app.auth.repository.RefreshTokenRepository;
import com.bank.app.auth.repository.UserRepository;

@Service
@Transactional
public class RefreshTokenService {

  private final RefreshTokenRepository refreshTokenRepository;
  private final UserRepository userRepository;
  private final JwtUtil jwtUtil;

  public RefreshTokenService(RefreshTokenRepository refreshTokenRepository,
      UserRepository userRepository, JwtUtil jwtUtil) {
    this.refreshTokenRepository = refreshTokenRepository;
    this.userRepository = userRepository;
    this.jwtUtil = jwtUtil;
  }

  public String createRefreshToken(User user) {
    var tokenBytes = new byte[32];
    new SecureRandom().nextBytes(tokenBytes);
    var token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
    var hash = hash(token);

    var entity = RefreshToken.builder()
        .user(user)
        .tokenHash(hash)
        .expiresAt(Instant.now().plusSeconds(jwtUtil.getRefreshTokenExpiration()))
        .build();
    refreshTokenRepository.save(entity);
    return token;
  }

  public AuthResponse refresh(String rawToken) {
    var hash = hash(rawToken);
    var stored = refreshTokenRepository.findByTokenHash(hash)
        .orElseThrow(() -> new IllegalArgumentException("Invalid refresh token"));
    if (stored.isRevoked()) {
      revokeAllForUser(stored.getUser().getId());
      throw new IllegalArgumentException("Refresh token already used — all tokens revoked for security");
    }
    if (stored.getExpiresAt().isBefore(Instant.now())) {
      throw new IllegalArgumentException("Refresh token expired");
    }
    stored.setRevoked(true);
    refreshTokenRepository.save(stored);

    var user = stored.getUser();
    var roles = List.of(user.getRoles().split(","));
    var accessToken = jwtUtil.generateAccessToken(user.getId(), user.getEmail(), roles);
    var newRefreshToken = createRefreshToken(user);
    return new AuthResponse(
        user.getId(),
        user.getEmail(),
        user.getFirstName(),
        user.getLastName(),
        roles,
        accessToken,
        newRefreshToken,
        jwtUtil.getAccessTokenExpiration());
  }

  public void revokeToken(String rawToken) {
    var hash = hash(rawToken);
    refreshTokenRepository.findByTokenHash(hash)
        .ifPresent(token -> revokeAllForUser(token.getUser().getId()));
  }

  public void revokeAllForUser(java.util.UUID userId) {
    refreshTokenRepository.deleteByUserId(userId);
  }

  private String hash(String token) {
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      var bytes = digest.digest(token.getBytes());
      return HexFormat.of().formatHex(bytes);
    } catch (Exception e) {
      throw new RuntimeException("Failed to hash token", e);
    }
  }
}
