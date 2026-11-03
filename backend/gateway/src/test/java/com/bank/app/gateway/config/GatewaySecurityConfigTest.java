package com.bank.app.gateway.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverter;

class GatewaySecurityConfigTest {

  @Test
  void jwtWithRolesClaimProducesAdminAuthority() {
    var converter = new SecurityConfig().jwtAuthenticationConverter();

    var jwt = Jwt.withTokenValue("test-token")
        .header("alg", "RS256")
        .claim("roles", List.of("ROLE_ADMIN"))
        .issuedAt(Instant.now())
        .build();

    var authentication = converter.convert(jwt).block();
    assertThat(authentication).isNotNull();
    assertThat(authentication.getAuthorities())
        .extracting(Object::toString)
        .contains("ROLE_ADMIN");
  }
}
