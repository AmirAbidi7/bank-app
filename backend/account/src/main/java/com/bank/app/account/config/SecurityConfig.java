package com.bank.app.account.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.bank.app.auth.JwtAuthFilter;
import com.bank.app.auth.JwtValidator;

@Configuration
@EnableWebSecurity
@Profile("!test")
public class SecurityConfig {

  @Value("${service.api-key:dev-account-api-key}")
  private String serviceApiKey;

  @Bean
  public SecurityFilterChain filterChain(HttpSecurity http,
      JwtAuthFilter jwtAuthFilter,
      ServiceAuthFilter serviceAuthFilter) throws Exception {
    http
      .csrf(csrf -> csrf.disable())
      .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(auth -> auth
        .requestMatchers("/actuator/health").permitAll()
        .requestMatchers("/admin/**").hasRole("ADMIN")
        .anyRequest().authenticated()
      )
      .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
      .addFilterBefore(serviceAuthFilter, JwtAuthFilter.class);
    return http.build();
  }

  @Bean
  public JwtAuthFilter jwtAuthFilter(JwtValidator jwtValidator) {
    return new JwtAuthFilter(jwtValidator, List.of("/actuator/health"));
  }

  @Bean
  public ServiceAuthFilter serviceAuthFilter() {
    return new ServiceAuthFilter(serviceApiKey);
  }

  @Bean
  public JwtValidator jwtValidator(java.security.interfaces.RSAPublicKey publicKey) {
    return new JwtValidator(publicKey);
  }
}
