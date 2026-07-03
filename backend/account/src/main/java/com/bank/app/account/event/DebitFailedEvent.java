package com.bank.app.account.event;

import java.util.*;

public record DebitFailedEvent(UUID accountId, UUID transferId, String reason) {

}
