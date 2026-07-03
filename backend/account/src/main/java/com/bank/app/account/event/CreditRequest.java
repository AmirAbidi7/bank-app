package com.bank.app.account.event;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreditRequest(
    @NotNull UUID accountId,
    @NotNull UUID transferId,
    @Positive BigDecimal amount) {
}
