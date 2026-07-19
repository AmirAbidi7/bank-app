package com.bank.app.gateway.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("!test")
public class RsaKeyConfig {

  @Value("${jwt.public-key-path}")
  private String publicKeyPath;

  @Bean
  public RSAPublicKey publicKey() throws Exception {
    var pem = Files.readString(Path.of(publicKeyPath));
    var base64 = pem
        .replace("-----BEGIN PUBLIC KEY-----", "")
        .replace("-----END PUBLIC KEY-----", "")
        .replaceAll("\\s", "");
    var bytes = Base64.getDecoder().decode(base64);
    var spec = new X509EncodedKeySpec(bytes);
    return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec);
  }
}
