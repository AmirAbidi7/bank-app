package com.bank.app.transaction.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;

import com.bank.app.transaction.dto.FlagAccountRequest;
import com.bank.app.transaction.dto.RiskContextResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class AccountClientTest {

  private static final String API_KEY = "test-service-key";
  private static final UUID ACCOUNT_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
  private static final UUID TRANSFER_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

  private final ObjectMapper objectMapper = new ObjectMapper();

  private StubHttpServer server;
  private AccountClient client;

  @BeforeEach
  void setUp() throws Exception {
    server = new StubHttpServer();
    client = new AccountClient(server.baseUrl(), API_KEY);
  }

  @AfterEach
  void tearDown() {
    server.close();
  }

  @Test
  void getRiskContext_sendsServiceKeyAndParsesCamelCaseResponse() {
    server.respond(200, """
        {
          "accountId": "%s",
          "status": "UNDER_REVIEW",
          "balance": 125.50,
          "createdAt": "2026-01-15T23:30:00Z"
        }
        """.formatted(ACCOUNT_ID));

    RiskContextResponse result = client.getRiskContext(ACCOUNT_ID);

    assertThat(result.accountId()).isEqualTo(ACCOUNT_ID);
    assertThat(result.status()).isEqualTo("UNDER_REVIEW");
    assertThat(result.balance()).isEqualByComparingTo("125.50");
    assertThat(result.createdAt()).isEqualTo(Instant.parse("2026-01-15T23:30:00Z"));

    StubHttpServer.RecordedRequest request = server.lastRequest();
    assertThat(request.method()).isEqualTo("GET");
    assertThat(request.path()).isEqualTo("/internal/accounts/" + ACCOUNT_ID + "/risk-context");
    assertThat(request.apiKey()).isEqualTo(API_KEY);
  }

  @Test
  void flagAccount_postsTransferIdReasonAndScoreWithServiceKey() throws Exception {
    server.respond(204, "");

    client.flagAccount(ACCOUNT_ID, new FlagAccountRequest(TRANSFER_ID, "NEW_RECIPIENT", 0.91));

    StubHttpServer.RecordedRequest request = server.lastRequest();
    assertThat(request.method()).isEqualTo("POST");
    assertThat(request.path()).isEqualTo("/internal/accounts/" + ACCOUNT_ID + "/flag");
    assertThat(request.apiKey()).isEqualTo(API_KEY);
    assertThat(request.contentType()).startsWith("application/json");

    JsonNode body = objectMapper.readTree(request.body());
    assertThat(body.get("transferId").asText()).isEqualTo(TRANSFER_ID.toString());
    assertThat(body.get("reason").asText()).isEqualTo("NEW_RECIPIENT");
    assertThat(body.get("score").asDouble()).isEqualTo(0.91);
  }

  @Test
  void getRiskContext_serverError_propagatesException() {
    server.respond(500, "{\"detail\":\"boom\"}");

    assertThatThrownBy(() -> client.getRiskContext(ACCOUNT_ID))
        .isInstanceOf(RestClientException.class);
  }

  @Test
  void getRiskContext_notFound_propagatesException() {
    server.respond(404, "Account not found");

    assertThatThrownBy(() -> client.getRiskContext(ACCOUNT_ID))
        .isInstanceOf(RestClientException.class);
  }

  @Test
  void flagAccount_serverError_propagatesException() {
    server.respond(500, "{\"detail\":\"boom\"}");

    assertThatThrownBy(() -> client.flagAccount(ACCOUNT_ID, new FlagAccountRequest(TRANSFER_ID, "reason", 0.5)))
        .isInstanceOf(RestClientException.class);
  }

  @Test
  void getRiskContext_parsesZeroBalance() {
    server.respond(200, """
        {"accountId":"%s","status":"ACTIVE","balance":0,"createdAt":"2026-02-01T00:00:00Z"}
        """.formatted(ACCOUNT_ID));

    RiskContextResponse result = client.getRiskContext(ACCOUNT_ID);

    assertThat(result.balance()).isEqualByComparingTo(BigDecimal.ZERO);
  }
}
