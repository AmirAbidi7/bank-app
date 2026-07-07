package com.bank.app.account.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CashWithdrawnEvent(UUID accountId, UUID operationId, BigDecimal amount, Instant timestamp) {
}
