package com.bank.app.transaction.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response of the fraud service's {@code POST /score}. Unknown fields are
 * ignored so the fraud service can add response metadata without breaking
 * this client.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FraudAssessment(
    String decision,
    double score,
    double threshold,
    @JsonProperty("model_version") String modelVersion,
    List<FraudReason> reasons) {
}
