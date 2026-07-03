package com.bank.app.account.event;

import java.util.*;

public record TransferEvent(Integer amount, UUID senderId, UUID recipientId) {

}
