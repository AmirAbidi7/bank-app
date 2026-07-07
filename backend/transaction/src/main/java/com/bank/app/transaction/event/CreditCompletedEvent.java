package com.bank.app.transaction.event;

import java.math.BigDecimal;
import java.util.UUID;

public record CreditCompletedEvent(UUID accountId, UUID transferId, BigDecimal newBalance) {
}
