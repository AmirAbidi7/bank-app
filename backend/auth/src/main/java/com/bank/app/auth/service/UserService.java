package com.bank.app.auth.service;

import java.util.List;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bank.app.auth.dto.AuthResponse;
import com.bank.app.auth.dto.LoginRequest;
import com.bank.app.auth.dto.RegisterRequest;
import com.bank.app.auth.dto.UserEmailResponse;
import com.bank.app.auth.entity.User;
import com.bank.app.auth.repository.UserRepository;

@Service
@Transactional
public class UserService {

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtUtil jwtUtil;
  private final RefreshTokenService refreshTokenService;

  public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
      JwtUtil jwtUtil, RefreshTokenService refreshTokenService) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtUtil = jwtUtil;
    this.refreshTokenService = refreshTokenService;
  }

  public AuthResponse register(RegisterRequest request) {
    if (userRepository.existsByEmail(request.email())) {
      throw new IllegalArgumentException("Email already registered");
    }
    var user = User.builder()
        .email(request.email())
        .firstName(request.firstName())
        .lastName(request.lastName())
        .password(passwordEncoder.encode(request.password()))
        .roles("ROLE_USER")
        .build();
    user = userRepository.save(user);
    return buildAuthResponse(user);
  }

  public AuthResponse login(LoginRequest request) {
    var user = userRepository.findByEmail(request.email())
        .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));
    if (!passwordEncoder.matches(request.password(), user.getPassword())) {
      throw new IllegalArgumentException("Invalid email or password");
    }
    if (!user.isEnabled()) {
      throw new IllegalStateException("Account is disabled");
    }
    return buildAuthResponse(user);
  }

  public UserEmailResponse getUserEmail(UUID userId) {
    var user = userRepository.findById(userId)
        .orElseThrow(() -> new IllegalArgumentException("User not found"));
    return new UserEmailResponse(user.getId(), user.getEmail());
  }

  private AuthResponse buildAuthResponse(User user) {
    var roles = List.of(user.getRoles().split(","));
    var accessToken = jwtUtil.generateAccessToken(user.getId(), user.getEmail(), roles);
    var refreshToken = refreshTokenService.createRefreshToken(user);
    return new AuthResponse(
        user.getId(),
        user.getEmail(),
        user.getFirstName(),
        user.getLastName(),
        roles,
        accessToken,
        refreshToken,
        jwtUtil.getAccessTokenExpiration());
  }
}
