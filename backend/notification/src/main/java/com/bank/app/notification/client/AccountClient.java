package com.bank.app.notification.client;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

@Service
public class AccountClient {

  private final RestTemplate restTemplate;
  private final String accountServiceUrl;
  private final String accountApiKey;
  private final String authServiceUrl;
  private final String authApiKey;

  public AccountClient(RestTemplate restTemplate,
      @Value("${account.service.url:http://account-service:8081}") String accountServiceUrl,
      @Value("${account.service.api-key:dev-account-api-key}") String accountApiKey,
      @Value("${auth.service.url:http://auth-service:8084}") String authServiceUrl,
      @Value("${auth.service.api-key:dev-auth-api-key}") String authApiKey) {
    this.restTemplate = restTemplate;
    this.accountServiceUrl = accountServiceUrl;
    this.accountApiKey = accountApiKey;
    this.authServiceUrl = authServiceUrl;
    this.authApiKey = authApiKey;
  }

  public String getEmail(UUID accountId) {
    UUID userId;
    try {
      var url = accountServiceUrl + "/accounts/" + accountId + "/user-id";
      var headers = new HttpHeaders();
      headers.add("X-Service-Api-Key", accountApiKey);
      var entity = new HttpEntity<>(headers);
      var response = restTemplate.exchange(url, HttpMethod.GET, entity, AccountUserIdResponse.class);
      userId = response.getBody().userId();
    } catch (HttpClientErrorException.NotFound e) {
      throw new IllegalArgumentException("Account not found: " + accountId);
    }

    try {
      var url = authServiceUrl + "/api/auth/internal/users/" + userId + "/email";
      var headers = new HttpHeaders();
      headers.add("X-Service-Api-Key", authApiKey);
      var entity = new HttpEntity<>(headers);
      var response = restTemplate.exchange(url, HttpMethod.GET, entity, UserEmailResponse.class);
      var email = response.getBody().email();
      if (email == null || email.isBlank()) {
        throw new IllegalArgumentException("User " + userId + " has no email");
      }
      return email;
    } catch (HttpClientErrorException.NotFound e) {
      throw new IllegalArgumentException("User not found: " + userId);
    }
  }

  private record AccountUserIdResponse(UUID accountId, UUID userId) {}
  private record UserEmailResponse(UUID userId, String email) {}
}
