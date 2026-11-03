package com.bank.app.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.bank.app.auth.entity.User;
import com.bank.app.auth.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AdminSeederTest {

  private static final String ADMIN_EMAIL = "admin@bank.local";
  private static final String ADMIN_PASSWORD = "ChangeMe123!";

  @Mock
  private UserRepository userRepository;

  @Mock
  private PasswordEncoder passwordEncoder;

  @InjectMocks
  private AdminSeeder adminSeeder;

  @BeforeEach
  void setUp() {
    ReflectionTestUtils.setField(adminSeeder, "adminEmail", ADMIN_EMAIL);
    ReflectionTestUtils.setField(adminSeeder, "adminPassword", ADMIN_PASSWORD);
  }

  @Test
  void run_createsAdminUser_whenNoAdminExists() {
    when(userRepository.existsByEmail(ADMIN_EMAIL)).thenReturn(false);
    when(passwordEncoder.encode(ADMIN_PASSWORD)).thenReturn("encoded-admin-password");
    when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

    adminSeeder.run(null);

    ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
    verify(userRepository).save(captor.capture());
    var user = captor.getValue();
    assertThat(user.getEmail()).isEqualTo(ADMIN_EMAIL);
    assertThat(user.getRoles()).isEqualTo("ROLE_ADMIN");
    assertThat(user.isEnabled()).isTrue();
  }

  @Test
  void run_isIdempotent_doesNotOverwriteExistingAdmin() {
    when(userRepository.existsByEmail(ADMIN_EMAIL)).thenReturn(true);

    adminSeeder.run(null);

    verify(userRepository, never()).save(any(User.class));
  }
}
