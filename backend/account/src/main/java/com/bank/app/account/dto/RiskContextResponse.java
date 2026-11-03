package com.bank.app.account.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.bank.app.account.enums.AccountStatus;

public record RiskContextResponse(
    UUID accountId,
    AccountStatus status,
    BigDecimal balance,
    Instant createdAt
) {
}
