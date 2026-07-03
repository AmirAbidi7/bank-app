package com.bank.app.account.event;

import java.util.*;

public record CreditFailedEvent(UUID accountId, UUID transferId, String reason) {

}
