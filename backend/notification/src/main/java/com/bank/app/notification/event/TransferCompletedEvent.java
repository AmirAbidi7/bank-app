package com.bank.app.notification.event;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferCompletedEvent(UUID transferId, UUID senderId, UUID recipientId, BigDecimal amount) {
}
