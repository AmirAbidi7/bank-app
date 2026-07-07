package com.bank.app.notification.client;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

@Service
public class AccountClient {

  private final RestTemplate restTemplate;
  private final String accountServiceUrl;

  @Autowired
  public AccountClient(RestTemplate restTemplate,
      @Value("${account.service.url:http://account-service:8081}") String accountServiceUrl) {
    this.restTemplate = restTemplate;
    this.accountServiceUrl = accountServiceUrl;
  }

  public String getEmail(UUID accountId) {
    try {
      var url = accountServiceUrl + "/accounts/" + accountId + "/email";
      var response = restTemplate.getForEntity(url, AccountEmailResponse.class);
      return response.getBody().email();
    } catch (HttpClientErrorException.NotFound e) {
      throw new IllegalArgumentException("Account not found: " + accountId);
    }
  }

  private record AccountEmailResponse(UUID accountId, String email) {}
}
