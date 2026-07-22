package com.bank.app.account.dto;

import java.util.UUID;

public record AccountUserIdResponse(UUID accountId, UUID userId) {
}
