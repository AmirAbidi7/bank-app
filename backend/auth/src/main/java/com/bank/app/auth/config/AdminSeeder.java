package com.bank.app.auth.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bank.app.auth.entity.User;
import com.bank.app.auth.repository.UserRepository;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class AdminSeeder implements ApplicationRunner {

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;

  @Value("${admin.email:admin@bank.local}")
  private String adminEmail;

  @Value("${admin.password:ChangeMe123!}")
  private String adminPassword;

  public AdminSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (userRepository.existsByEmail(adminEmail)) {
      return;
    }

    var user = User.builder()
        .email(adminEmail)
        .firstName("Admin")
        .lastName("Bank")
        .password(passwordEncoder.encode(adminPassword))
        .roles("ROLE_ADMIN")
        .enabled(true)
        .build();
    userRepository.save(user);
    log.info("Admin user seeded for email {}", adminEmail);
  }
}
