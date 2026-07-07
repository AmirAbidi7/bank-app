package com.bank.app.transaction.event;

import java.util.UUID;

public record CreditFailedEvent(UUID accountId, UUID transferId, String reason) {
}
