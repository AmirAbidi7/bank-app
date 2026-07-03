package com.bank.app.account.dto;

import java.util.*;

public record CreditFailedEvent(UUID accountId, UUID transferId, String reason) {

}
