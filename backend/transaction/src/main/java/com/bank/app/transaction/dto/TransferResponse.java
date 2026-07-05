package com.bank.app.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.bank.app.transaction.entity.Transaction;
import com.bank.app.transaction.enums.TransactionStatus;

public record TransferResponse(
    UUID id,
    BigDecimal amount,
    TransactionStatus status,
    UUID senderAccountId,
    UUID recipientAccountId,
    Instant createdAt,
    Instant updatedAt) {

  public static TransferResponse from(Transaction t) {
    return new TransferResponse(
        t.getId(),
        t.getAmount(),
        t.getTransactionStatus(),
        t.getSenderID(),
        t.getRecipientID(),
        t.getCreatedAt(),
        t.getUpdatedAt());
  }
}
