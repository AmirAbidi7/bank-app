package com.bank.app.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.bank.app.transaction.entity.Transaction;
import com.bank.app.transaction.enums.TransactionStatus;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

public record AdminTransferResponse(
    UUID id,
    BigDecimal amount,
    TransactionStatus status,
    UUID senderAccountId,
    UUID recipientAccountId,
    Instant createdAt,
    Instant updatedAt,
    Double fraudScore,
    List<String> fraudReasons,
    String fraudModelVersion,
    Instant fraudCheckedAt) {

  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
  private static final TypeReference<List<FraudReason>> REASON_LIST = new TypeReference<>() {
  };

  public static AdminTransferResponse from(Transaction transaction) {
    return new AdminTransferResponse(
        transaction.getId(),
        transaction.getAmount(),
        transaction.getTransactionStatus(),
        transaction.getSenderID(),
        transaction.getRecipientID(),
        transaction.getCreatedAt(),
        transaction.getUpdatedAt(),
        transaction.getFraudScore(),
        parseReasonMessages(transaction.getFraudReasons()),
        transaction.getFraudModelVersion(),
        transaction.getFraudCheckedAt());
  }

  private static List<String> parseReasonMessages(String rawReasons) {
    if (rawReasons == null || rawReasons.isBlank()) {
      return List.of();
    }
    try {
      var reasons = OBJECT_MAPPER.readValue(rawReasons, REASON_LIST);
      if (reasons == null) {
        return List.of();
      }
      return reasons.stream()
          .filter(Objects::nonNull)
          .map(FraudReason::message)
          .filter(Objects::nonNull)
          .toList();
    } catch (JacksonException e) {
      return List.of(rawReasons);
    }
  }
}
