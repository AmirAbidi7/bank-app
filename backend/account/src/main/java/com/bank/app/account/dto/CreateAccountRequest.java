package com.bank.app.account.dto;

import java.math.BigDecimal;

import org.hibernate.validator.constraints.Length;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.PositiveOrZero;

public record CreateAccountRequest(
    @Length(min = 2, max = 20) String name,
    @NotNull String cardNumber,
    @Positive @Max(12) Integer expiryMonth,
    @Positive @Min(26) @Max(99) Integer expiryYear,
    @PositiveOrZero BigDecimal initialBalance,
    @Email String email,
    @Pattern(regexp = "\\d{8}") String phoneNumber) {
}
