package com.bank.app.auth;

import java.security.interfaces.RSAPublicKey;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;

public class JwtValidator {

  private final RSAPublicKey publicKey;

  public JwtValidator(RSAPublicKey publicKey) {
    this.publicKey = publicKey;
  }

  public JwtClaims validate(String token) {
    try {
      var signedJWT = SignedJWT.parse(token);
      JWSVerifier verifier = new RSASSAVerifier(publicKey);
      if (!signedJWT.verify(verifier)) {
        throw new SecurityException("Invalid JWT signature");
      }
      var claims = signedJWT.getJWTClaimsSet();
      if (claims.getExpirationTime().before(new Date())) {
        throw new SecurityException("JWT expired");
      }
      return new JwtClaims(
          UUID.fromString(claims.getSubject()),
          claims.getStringClaim("email"),
          castRoles(claims.getStringListClaim("roles")),
          claims.getIssueTime(),
          claims.getExpirationTime());
    } catch (SecurityException e) {
      throw e;
    } catch (Exception e) {
      throw new SecurityException("Invalid JWT: " + e.getMessage(), e);
    }
  }

  @SuppressWarnings("unchecked")
  private List<String> castRoles(List<String> roles) {
    return roles != null ? roles : List.of();
  }

  public record JwtClaims(
      UUID userId,
      String email,
      List<String> roles,
      Date issuedAt,
      Date expiresAt) {
  }
}
