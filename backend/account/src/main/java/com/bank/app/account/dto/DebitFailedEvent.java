package com.bank.app.account.dto;

import java.util.*;

public record DebitFailedEvent(UUID accountId, UUID transferId, String reason) {

}
