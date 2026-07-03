package com.bank.app.account.event;

import java.util.*;

public record DebitCompletedEvent(UUID accountId, UUID transferId, java.math.BigDecimal newBalance) {

}
