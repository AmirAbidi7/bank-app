package com.bank.app.account.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Positive;

public record CashOperationRequest(
    @Positive BigDecimal amount,
    String idempotencyKey
) {}
