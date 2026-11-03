package com.bank.app.transaction.client;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bank.app.transaction.dto.FraudAssessment;
import com.bank.app.transaction.dto.FraudFeatures;

/**
 * Client for the fraud service's internal {@code POST /score}.
 *
 * <p>The fraud service is an optional dependency of the transfer flow: any
 * transport error (connect/read timeout, 5xx, connection refused) yields
 * {@link Optional#empty()} so the caller can apply its local fallback rule.</p>
 */
@Component
public class FraudClient {

  private static final Logger log = LoggerFactory.getLogger(FraudClient.class);

  private final RestClient restClient;

  public FraudClient(@Value("${fraud.service.url}") String baseUrl) {
    this.restClient = ServiceRestClient.create(baseUrl);
  }

  public Optional<FraudAssessment> score(FraudFeatures features) {
    try {
      return Optional.ofNullable(restClient.post()
          .uri("/score")
          .contentType(MediaType.APPLICATION_JSON)
          .body(features)
          .retrieve()
          .body(FraudAssessment.class));
    } catch (RestClientException e) {
      log.warn("Fraud service unavailable, falling back to local checks: {}", e.getMessage());
      return Optional.empty();
    }
  }
}
