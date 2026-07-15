package com.bank.app.gateway.auth.service;

import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bank.app.gateway.auth.dto.AuthResponse;
import com.bank.app.gateway.auth.dto.LoginRequest;
import com.bank.app.gateway.auth.dto.RegisterRequest;
import com.bank.app.gateway.auth.entity.User;
import com.bank.app.gateway.auth.repository.UserRepository;

@Service
@Transactional
@Profile("!test")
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

  private AuthResponse buildAuthResponse(User user) {
    var roles = List.of(user.getRoles().split(","));
    var accessToken = jwtUtil.generateAccessToken(user.getId(), user.getEmail(), roles);
    var refreshToken = refreshTokenService.createRefreshToken(user);
    return new AuthResponse(
        user.getId(),
        user.getEmail(),
        roles,
        accessToken,
        refreshToken,
        jwtUtil.getAccessTokenExpiration());
  }
}
