package com.bank.app.account.event;

import java.util.*;

public record CreditCompletedEvent(UUID accountId, UUID transferId, java.math.BigDecimal newBalance) {

}
