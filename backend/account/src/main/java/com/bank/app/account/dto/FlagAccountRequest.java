package com.bank.app.account.dto;

import java.util.UUID;

public record FlagAccountRequest(
    UUID transferId,
    String reason,
    double score
) {
}
