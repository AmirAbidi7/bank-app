package com.bank.app.notification.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CashDepositedEvent(UUID accountId, UUID operationId, BigDecimal amount, Instant timestamp) {
}
