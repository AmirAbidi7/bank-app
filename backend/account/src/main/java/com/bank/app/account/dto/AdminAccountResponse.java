package com.bank.app.account.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.bank.app.account.entity.Account;
import com.bank.app.account.enums.AccountStatus;

public record AdminAccountResponse(
    UUID id,
    UUID userId,
    String name,
    String cardNumber,
    BigDecimal balance,
    AccountStatus status,
    String reviewReason,
    Instant flaggedAt,
    UUID flaggedByTransferId,
    Instant createdAt
) {
  public static AdminAccountResponse fromAccount(Account account) {
    var raw = account.getCardNumber().replace(" ", "");
    var cardNumber = raw.length() >= 4 ? raw.substring(raw.length() - 4) : raw;

    return new AdminAccountResponse(
        account.getId(), account.getUserId(), account.getName(), cardNumber, account.getBalance(),
        account.getStatus(), account.getReviewReason(), account.getFlaggedAt(),
        account.getFlaggedByTransferId(), account.getCreatedAt());
  }
}
