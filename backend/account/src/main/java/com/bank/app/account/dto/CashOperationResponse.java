package com.bank.app.account.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.bank.app.account.entity.CashOperation;
import com.bank.app.account.enums.CashOperationStatus;
import com.bank.app.account.enums.CashOperationType;

public record CashOperationResponse(
    UUID id,
    UUID accountId,
    CashOperationType type,
    BigDecimal amount,
    CashOperationStatus status,
    String failureReason,
    Instant createdAt
) {
  public static CashOperationResponse fromEntity(CashOperation op) {
    return new CashOperationResponse(
        op.getId(), op.getAccountId(), op.getType(),
        op.getAmount(), op.getStatus(), op.getFailureReason(), op.getCreatedAt());
  }
}
