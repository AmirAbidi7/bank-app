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
  private final String apiKey;

  public AccountClient(RestTemplate restTemplate,
      @Value("${account.service.url:http://account-service:8081}") String accountServiceUrl,
      @Value("${account.service.api-key:dev-account-api-key}") String apiKey) {
    this.restTemplate = restTemplate;
    this.accountServiceUrl = accountServiceUrl;
    this.apiKey = apiKey;
  }

  public String getEmail(UUID accountId) {
    try {
      var url = accountServiceUrl + "/accounts/" + accountId + "/email";
      var headers = new HttpHeaders();
      headers.add("X-Service-Api-Key", apiKey);
      var entity = new HttpEntity<>(headers);
      var response = restTemplate.exchange(url, HttpMethod.GET, entity, AccountEmailResponse.class);
      return response.getBody().email();
    } catch (HttpClientErrorException.NotFound e) {
      throw new IllegalArgumentException("Account not found: " + accountId);
    }
  }

  private record AccountEmailResponse(UUID accountId, String email) {}
}
