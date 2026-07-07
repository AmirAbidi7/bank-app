package com.bank.app.transaction.event;

import java.math.BigDecimal;
import java.util.UUID;

public record DebitCompletedEvent(UUID accountId, UUID transferId, BigDecimal newBalance) {
}
