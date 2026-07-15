package com.bank.app.gateway.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import jakarta.annotation.PostConstruct;

@Configuration
@Profile("!test")
public class RsaKeyConfig {

  @Value("${jwt.public-key-path}")
  private String publicKeyPath;

  @Value("${jwt.private-key-path}")
  private String privateKeyPath;

  @PostConstruct
  public void ensureKeysExist() throws Exception {
    var pubPath = Path.of(publicKeyPath);
    var privPath = Path.of(privateKeyPath);
    if (Files.exists(pubPath) && Files.exists(privPath)) {
      return;
    }
    var gen = KeyPairGenerator.getInstance("RSA");
    gen.initialize(2048);
    var pair = gen.generateKeyPair();

    Files.createDirectories(pubPath.getParent());
    writePem(privPath, "PRIVATE KEY", pair.getPrivate().getEncoded());
    writePem(pubPath, "PUBLIC KEY", pair.getPublic().getEncoded());
  }

  private void writePem(Path path, String label, byte[] der) throws Exception {
    var b64 = Base64.getMimeEncoder().encodeToString(der);
    Files.writeString(path, "-----BEGIN " + label + "-----\n" + b64 + "\n-----END " + label + "-----\n");
  }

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

  @Bean
  public RSAPrivateKey privateKey() throws Exception {
    var pem = Files.readString(Path.of(privateKeyPath));
    var base64 = pem
        .replace("-----BEGIN PRIVATE KEY-----", "")
        .replace("-----END PRIVATE KEY-----", "")
        .replaceAll("\\s", "");
    var bytes = Base64.getDecoder().decode(base64);
    var spec = new PKCS8EncodedKeySpec(bytes);
    return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(spec);
  }
}
