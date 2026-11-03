package com.bank.app.transaction.client;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.bank.app.transaction.dto.FlagAccountRequest;
import com.bank.app.transaction.dto.RiskContextResponse;

/**
 * Client for the account service's internal API.
 *
 * <p>Transport and HTTP errors propagate to the caller so the transaction
 * flow can turn them into an HTTP 503 instead of scoring against missing
 * account data.</p>
 */
@Component
public class AccountClient {

  private static final String SERVICE_API_KEY_HEADER = "X-Service-Api-Key";

  private final RestClient restClient;
  private final String apiKey;

  public AccountClient(
      @Value("${account.service.url}") String baseUrl,
      @Value("${account.service.api-key}") String apiKey) {
    this.restClient = ServiceRestClient.create(baseUrl);
    this.apiKey = apiKey;
  }

  public RiskContextResponse getRiskContext(UUID accountId) {
    return restClient.get()
        .uri("/internal/accounts/{id}/risk-context", accountId)
        .header(SERVICE_API_KEY_HEADER, apiKey)
        .retrieve()
        .body(RiskContextResponse.class);
  }

  public void flagAccount(UUID accountId, FlagAccountRequest request) {
    restClient.post()
        .uri("/internal/accounts/{id}/flag", accountId)
        .header(SERVICE_API_KEY_HEADER, apiKey)
        .contentType(MediaType.APPLICATION_JSON)
        .body(request)
        .retrieve()
        .toBodilessEntity();
  }
}
