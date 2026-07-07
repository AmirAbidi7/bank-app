package com.bank.app.transaction.event;

import java.util.UUID;

public record DebitFailedEvent(UUID accountId, UUID transferId, String reason) {
}
