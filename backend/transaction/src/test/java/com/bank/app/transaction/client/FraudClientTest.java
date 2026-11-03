package com.bank.app.transaction.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bank.app.transaction.dto.FraudAssessment;
import com.bank.app.transaction.dto.FraudFeatures;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class FraudClientTest {

  private static final UUID TRANSFER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID SENDER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
  private static final UUID RECIPIENT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

  private final ObjectMapper objectMapper = new ObjectMapper();

  private StubHttpServer server;
  private FraudClient client;

  @BeforeEach
  void setUp() throws Exception {
    server = new StubHttpServer();
    client = new FraudClient(server.baseUrl());
  }

  @AfterEach
  void tearDown() {
    server.close();
  }

  private FraudFeatures sampleFeatures() {
    return new FraudFeatures(
        TRANSFER_ID,
        SENDER_ID,
        RECIPIENT_ID,
        new BigDecimal("2500.00"),
        new BigDecimal("4000.00"),
        420,
        14,
        3,
        5,
        4,
        new BigDecimal("150.00"),
        true,
        new BigDecimal("900.00"));
  }

  @Test
  void score_validResponse_parsesAssessment() {
    server.respond(200, """
        {
          "decision": "BLOCK",
          "score": 0.91,
          "threshold": 0.396208,
          "model_version": "paysim-v1",
          "latency_ms": 12,
          "reasons": [
            {"code": "NEW_RECIPIENT", "message": "Recipient has never received from this sender"},
            {"code": "MODEL_HIGH_RISK", "message": "Model score is high"}
          ]
        }
        """);

    Optional<FraudAssessment> result = client.score(sampleFeatures());

    assertThat(result).isPresent();
    FraudAssessment assessment = result.get();
    assertThat(assessment.decision()).isEqualTo("BLOCK");
    assertThat(assessment.score()).isEqualTo(0.91);
    assertThat(assessment.threshold()).isEqualTo(0.396208);
    assertThat(assessment.modelVersion()).isEqualTo("paysim-v1");
    assertThat(assessment.reasons()).hasSize(2);
    assertThat(assessment.reasons().get(0).code()).isEqualTo("NEW_RECIPIENT");
    assertThat(assessment.reasons().get(0).message())
        .isEqualTo("Recipient has never received from this sender");
    assertThat(assessment.reasons().get(1).code()).isEqualTo("MODEL_HIGH_RISK");
  }

  @Test
  void score_allowResponse_parsesEmptyReasons() {
    server.respond(200, """
        {"decision":"ALLOW","score":0.02,"threshold":0.4,"model_version":"v1","reasons":[]}
        """);

    Optional<FraudAssessment> result = client.score(sampleFeatures());

    assertThat(result).isPresent();
    assertThat(result.get().decision()).isEqualTo("ALLOW");
    assertThat(result.get().reasons()).isEmpty();
  }

  @Test
  void score_postsSnakeCaseBodyToScoreEndpoint() throws Exception {
    server.respond(200, """
        {"decision":"ALLOW","score":0.1,"threshold":0.4,"model_version":"v1","reasons":[]}
        """);

    client.score(sampleFeatures());

    StubHttpServer.RecordedRequest request = server.lastRequest();
    assertThat(request.method()).isEqualTo("POST");
    assertThat(request.path()).isEqualTo("/score");

    JsonNode body = objectMapper.readTree(request.body());
    assertThat(body.get("transfer_id").asText()).isEqualTo(TRANSFER_ID.toString());
    assertThat(body.get("sender_account_id").asText()).isEqualTo(SENDER_ID.toString());
    assertThat(body.get("recipient_account_id").asText()).isEqualTo(RECIPIENT_ID.toString());
    assertThat(body.get("amount").decimalValue()).isEqualByComparingTo("2500.00");
    assertThat(body.get("sender_balance").decimalValue()).isEqualByComparingTo("4000.00");
    assertThat(body.get("sender_account_age_days").asInt()).isEqualTo(420);
    assertThat(body.get("hour_of_day").asInt()).isEqualTo(14);
    assertThat(body.get("day_of_week").asInt()).isEqualTo(3);
    assertThat(body.get("tx_count_last_24h").asInt()).isEqualTo(5);
    assertThat(body.get("distinct_recipients_last_24h").asInt()).isEqualTo(4);
    assertThat(body.get("avg_amount_last_30d").decimalValue()).isEqualByComparingTo("150.00");
    assertThat(body.get("is_new_recipient").asBoolean()).isTrue();
    assertThat(body.get("recipient_balance").decimalValue()).isEqualByComparingTo("900.00");

    assertThat(fieldNames(body)).containsExactlyInAnyOrder(
        "transfer_id", "sender_account_id", "recipient_account_id", "amount", "sender_balance",
        "sender_account_age_days", "hour_of_day", "day_of_week", "tx_count_last_24h",
        "distinct_recipients_last_24h", "avg_amount_last_30d", "is_new_recipient", "recipient_balance");
  }

  @Test
  void score_nullAverage_isSentAsJsonNull() throws Exception {
    server.respond(200, """
        {"decision":"ALLOW","score":0.1,"threshold":0.4,"model_version":"v1","reasons":[]}
        """);
    FraudFeatures features = new FraudFeatures(
        TRANSFER_ID, SENDER_ID, RECIPIENT_ID, new BigDecimal("10.00"), new BigDecimal("100.00"),
        30, 9, 0, 0, 0, null, true, new BigDecimal("50.00"));

    client.score(features);

    JsonNode body = objectMapper.readTree(server.lastRequest().body());
    assertThat(body.get("avg_amount_last_30d").isNull()).isTrue();
  }

  @Test
  void score_serverError_returnsEmpty() {
    server.respond(500, "{\"detail\":\"boom\"}");

    assertThat(client.score(sampleFeatures())).isEmpty();
  }

  @Test
  void score_readTimeout_returnsEmpty() {
    server.respond(200, """
        {"decision":"ALLOW","score":0.1,"threshold":0.4,"model_version":"v1","reasons":[]}
        """).delay(2500);

    long startedAt = System.nanoTime();

    assertThat(client.score(sampleFeatures())).isEmpty();
    assertThat(Duration.ofNanos(System.nanoTime() - startedAt))
        .isGreaterThanOrEqualTo(Duration.ofMillis(1900));
  }

  @Test
  void score_connectionRefused_returnsEmpty() {
    FraudClient unreachableClient = new FraudClient("http://127.0.0.1:1");

    assertThat(unreachableClient.score(sampleFeatures())).isEmpty();
  }

  private static Set<String> fieldNames(JsonNode node) {
    var names = new HashSet<String>();
    node.fieldNames().forEachRemaining(names::add);
    return names;
  }
}
