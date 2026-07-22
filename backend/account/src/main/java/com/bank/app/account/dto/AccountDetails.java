package com.bank.app.account.dto;

import java.math.BigDecimal;
import java.util.UUID;

import org.hibernate.validator.constraints.Length;

import com.bank.app.account.entity.Account;
import com.bank.app.account.enums.AccountStatus;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record AccountDetails(UUID id, @Length(min = 4, max = 4) String cardNumber, @NotNull String name,
    @PositiveOrZero BigDecimal balance, @NotNull AccountStatus status) {

  public static AccountDetails fromAccount(Account account) {
    var raw = account.getCardNumber().replace(" ", "");
    var cardNumber = raw.length() >= 4 ? raw.substring(raw.length() - 4) : raw;

    return new AccountDetails(account.getId(), cardNumber, account.getName(), account.getBalance(),
        account.getStatus());
  }

}
