package com.bank.app.account.dto;

import java.util.UUID;

public record AccountEmailResponse(UUID accountId, String email) {
}
