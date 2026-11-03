package com.bank.app.transaction.dto;

import java.util.UUID;

public record FlagAccountRequest(
    UUID transferId,
    String reason,
    double score) {
}
