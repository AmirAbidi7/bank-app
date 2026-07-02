package com.bank.app.account.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bank.app.account.dto.AccountDetails;
import com.bank.app.account.dto.BalanceResponse;
import com.bank.app.account.dto.CreateAccountRequest;
import com.bank.app.account.entity.Account;
import com.bank.app.account.enums.AccountStatus;
import com.bank.app.account.event.AccountEventProducer;
import com.bank.app.account.repository.AccountRepository;

import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class AccountService {

  private final AccountRepository accountRepository;
  private final AccountEventProducer eventProducer;

  @Transactional
  public AccountDetails createAccount(CreateAccountRequest request, UUID userId) {
    var account = new Account();
    account.setName(request.name());
    account.setCardNumber(request.cardNumber());
    account.setExpiryMonth(request.expiryMonth());
    account.setExpiryYear(request.expiryYear());
    account.setBalance(request.initialBalance() != null ? request.initialBalance() : BigDecimal.ZERO);
    account.setPhoneNumber(request.phoneNumber());
    account.setUserId(userId);
    account.setStatus(AccountStatus.ACTIVE);

    var saved = accountRepository.save(account);
    return AccountDetails.fromAccount(saved);
  }

  @Transactional(readOnly = true)
  public AccountDetails getAccountById(UUID id, UUID userId) {
    var account = accountRepository.findByIdAndUserId(id, userId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found or access denied"));
    return AccountDetails.fromAccount(account);
  }

  @Transactional(readOnly = true)
  public BalanceResponse getBalance(UUID id, UUID userId) {
    var account = accountRepository.findByIdAndUserId(id, userId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found or access denied"));
    return new BalanceResponse(account.getId(), account.getBalance());
  }

  @Transactional(readOnly = true)
  public List<AccountDetails> getAccountsByUser(UUID userId) {
    return accountRepository.findAllByUserId(userId).stream()
        .map(AccountDetails::fromAccount)
        .toList();
  }

  @Transactional
  public void debit(UUID accountId, BigDecimal amount, UUID transferId) {
    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("Debit amount must be positive");
    }

    var account = accountRepository.findByIdWithLocking(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));

    if (account.getStatus() != AccountStatus.ACTIVE) {
      // TODO: eventProducer.publishDebitFailed(accountId, transferId, "Account is " + account.getStatus().name().toLowerCase());
      throw new IllegalStateException("Account is " + account.getStatus().name().toLowerCase());
    }

    if (account.getBalance().compareTo(amount) < 0) {
      // TODO: eventProducer.publishDebitFailed(accountId, transferId, "Insufficient funds");
      throw new IllegalStateException("Insufficient funds");
    }

    account.setBalance(account.getBalance().subtract(amount));
    accountRepository.save(account);

    // TODO: eventProducer.publishDebitCompleted(accountId, transferId, account.getBalance());
  }

  @Transactional
  public void credit(UUID accountId, BigDecimal amount, UUID transferId) {
    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("Credit amount must be positive");
    }

    var account = accountRepository.findByIdWithLocking(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));

    if (account.getStatus() == AccountStatus.CLOSED) {
      // TODO: eventProducer.publishCreditFailed(accountId, transferId, "Account is closed");
      throw new IllegalStateException("Account is closed");
    }

    account.setBalance(account.getBalance().add(amount));
    accountRepository.save(account);

    // TODO: eventProducer.publishCreditCompleted(accountId, transferId, account.getBalance());
  }

  @Transactional
  public AccountDetails freezeAccount(UUID id, UUID userId) {
    var account = accountRepository.findByIdAndUserId(id, userId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found or access denied"));

    if (account.getStatus() == AccountStatus.CLOSED) {
      throw new IllegalStateException("Cannot freeze a closed account");
    }

    account.setStatus(AccountStatus.FROZEN);
    var saved = accountRepository.save(account);
    return AccountDetails.fromAccount(saved);
  }

  @Transactional
  public AccountDetails closeAccount(UUID id, UUID userId) {
    var account = accountRepository.findByIdAndUserId(id, userId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found or access denied"));

    if (account.getBalance().compareTo(BigDecimal.ZERO) != 0) {
      throw new IllegalStateException("Cannot close an account with non-zero balance");
    }

    account.setStatus(AccountStatus.CLOSED);
    var saved = accountRepository.save(account);
    return AccountDetails.fromAccount(saved);
  }
}
