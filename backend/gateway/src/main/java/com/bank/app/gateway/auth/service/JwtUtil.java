package com.bank.app.gateway.auth.service;

import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;



import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

public class JwtUtil {

  private final RSAPrivateKey privateKey;
  private final RSAPublicKey publicKey;
  private final long accessTokenExpiration;
  private final long refreshTokenExpiration;

  public JwtUtil(RSAPrivateKey privateKey, RSAPublicKey publicKey) {
    this.privateKey = privateKey;
    this.publicKey = publicKey;
    this.accessTokenExpiration = 900L;        // 15 minutes
    this.refreshTokenExpiration = 604800L;    // 7 days
  }

  public String generateAccessToken(UUID userId, String email, List<String> roles) {
    var now = Instant.now();
    var claims = new JWTClaimsSet.Builder()
        .subject(userId.toString())
        .claim("email", email)
        .claim("roles", roles)
        .issueTime(Date.from(now))
        .expirationTime(Date.from(now.plusSeconds(accessTokenExpiration)))
        .build();
    return sign(claims);
  }

  public long getAccessTokenExpiration() {
    return accessTokenExpiration;
  }

  public long getRefreshTokenExpiration() {
    return refreshTokenExpiration;
  }

  private String sign(JWTClaimsSet claims) {
    try {
      var signer = new RSASSASigner(privateKey);
      var signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
      signedJWT.sign(signer);
      return signedJWT.serialize();
    } catch (Exception e) {
      throw new RuntimeException("Failed to sign JWT", e);
    }
  }
}
