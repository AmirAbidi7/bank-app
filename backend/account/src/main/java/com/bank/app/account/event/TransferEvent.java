package com.bank.app.account.event;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferEvent(BigDecimal amount, UUID senderId, UUID recipientId) {

}
