package com.bank.app.transaction.event;

import java.math.BigDecimal;
import java.util.UUID;

public record CreditRequest(
    UUID accountId,
    UUID transferId,
    BigDecimal amount) {
}
