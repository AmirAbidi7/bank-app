package com.bank.app.gateway.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.bank.app.auth.JwtAuthFilter;
import com.bank.app.auth.JwtValidator;
import com.bank.app.gateway.auth.service.JwtUtil;

@Configuration
@EnableWebSecurity
@Profile("!test")
public class SecurityConfig {

  @Bean
  public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter) throws Exception {
    http
      .csrf(csrf -> csrf.disable())
      .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(auth -> auth
        .requestMatchers("/api/auth/**").permitAll()
        .requestMatchers("/actuator/health").permitAll()
        .anyRequest().authenticated()
      )
      .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
    return http.build();
  }

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  public JwtAuthFilter jwtAuthFilter(JwtValidator jwtValidator) {
    return new JwtAuthFilter(jwtValidator, List.of("/api/auth", "/actuator/health"));
  }

  @Bean
  public JwtValidator jwtValidator(java.security.interfaces.RSAPublicKey publicKey) {
    return new JwtValidator(publicKey);
  }

  @Bean
  public JwtUtil jwtUtil(java.security.interfaces.RSAPrivateKey privateKey,
      java.security.interfaces.RSAPublicKey publicKey) {
    return new JwtUtil(privateKey, publicKey);
  }
}
