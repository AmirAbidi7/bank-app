package com.bank.app.transaction.dto;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateTransferRequest(
    @NotNull UUID senderAccountId,
    @NotNull UUID recipientAccountId,
    @NotNull @Positive BigDecimal amount,
    String idempotencyKey) {
}
