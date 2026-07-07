package com.bank.app.transaction.event;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferFailedEvent(UUID transferId, UUID senderId, UUID recipientId, BigDecimal amount, String reason) {
}
