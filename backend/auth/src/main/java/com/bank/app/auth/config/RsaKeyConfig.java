package com.bank.app.auth.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import com.bank.app.auth.service.JwtUtil;

@Configuration
@Profile("!test")
public class RsaKeyConfig {

  @Value("${jwt.public-key-path}")
  private String publicKeyPath;

  @Value("${jwt.private-key-path}")
  private String privateKeyPath;

  @Bean
  public RSAPublicKey publicKey() throws Exception {
    return loadPublicKey(Path.of(publicKeyPath));
  }

  @Bean
  public RSAPrivateKey privateKey() throws Exception {
    return loadPrivateKey(Path.of(privateKeyPath));
  }

  @Bean
  public JwtUtil jwtUtil(RSAPrivateKey privateKey, RSAPublicKey publicKey) {
    return new JwtUtil(privateKey, publicKey);
  }

  private RSAPublicKey loadPublicKey(Path path) throws Exception {
    var pem = Files.readString(path);
    var base64 = pem
        .replace("-----BEGIN PUBLIC KEY-----", "")
        .replace("-----END PUBLIC KEY-----", "")
        .replaceAll("\\s", "");
    var bytes = Base64.getDecoder().decode(base64);
    var spec = new X509EncodedKeySpec(bytes);
    return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec);
  }

  private RSAPrivateKey loadPrivateKey(Path path) throws Exception {
    var pem = Files.readString(path);
    var base64 = pem
        .replace("-----BEGIN PRIVATE KEY-----", "")
        .replace("-----END PRIVATE KEY-----", "")
        .replaceAll("\\s", "");
    var bytes = Base64.getDecoder().decode(base64);
    var spec = new PKCS8EncodedKeySpec(bytes);
    return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(spec);
  }
}
