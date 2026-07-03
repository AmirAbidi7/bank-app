package com.bank.app.account.dto;

import java.util.*;

public record CreditCompletedEvent(UUID accountId, UUID transferId, java.math.BigDecimal newBalance) {

}
