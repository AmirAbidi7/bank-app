package com.bank.app.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Transaction-service-local view of the account service's internal risk
 * context. {@code status} is kept as a string so this service does not depend
 * on account-service classes; callers compare it with {@code "ACTIVE"}.
 */
public record RiskContextResponse(
    UUID accountId,
    String status,
    BigDecimal balance,
    Instant createdAt) {
}
