package com.bank.app.auth;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.bank.app.auth.service.JwtUtil;

@TestConfiguration
@Profile("test")
public class TestAuthConfig {

  @Bean
  KeyPair testKeyPair() throws Exception {
    var gen = KeyPairGenerator.getInstance("RSA");
    gen.initialize(2048);
    return gen.generateKeyPair();
  }

  @Bean
  RSAPublicKey testPublicKey(KeyPair pair) {
    return (RSAPublicKey) pair.getPublic();
  }

  @Bean
  RSAPrivateKey testPrivateKey(KeyPair pair) {
    return (RSAPrivateKey) pair.getPrivate();
  }

  @Bean
  JwtUtil jwtUtil(RSAPrivateKey privateKey, RSAPublicKey publicKey) {
    return new JwtUtil(privateKey, publicKey);
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }
}
