package com.bank.app.auth.config;

import java.io.IOException;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class ServiceAuthFilter extends OncePerRequestFilter {

  private final String expectedApiKey;

  public ServiceAuthFilter(@Value("${service.api-key:dev-auth-api-key}") String expectedApiKey) {
    this.expectedApiKey = expectedApiKey;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request,
      HttpServletResponse response,
      FilterChain filterChain) throws ServletException, IOException {

    var apiKey = request.getHeader("X-Service-Api-Key");
    if (apiKey != null) {
      if (!expectedApiKey.equals(apiKey)) {
        response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid service API key");
        return;
      }
      var auth = new UsernamePasswordAuthenticationToken(
          new ServicePrincipal("notification-service"), null,
          List.of(new SimpleGrantedAuthority("ROLE_SERVICE")));
      SecurityContextHolder.getContext().setAuthentication(auth);
    }
    filterChain.doFilter(request, response);
  }

  public record ServicePrincipal(String serviceName) {}
}
