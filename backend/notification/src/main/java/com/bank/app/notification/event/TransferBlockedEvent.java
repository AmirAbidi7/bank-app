package com.bank.app.notification.event;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferBlockedEvent(
    UUID transferId,
    UUID senderId,
    UUID recipientId,
    BigDecimal amount,
    String reason,
    double score) {
}
