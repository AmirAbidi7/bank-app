package com.bank.app.account.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bank.app.account.dto.AccountCardResponse;
import com.bank.app.account.dto.AccountDetails;
import com.bank.app.account.dto.AccountUserIdResponse;
import com.bank.app.account.dto.AdminAccountResponse;
import com.bank.app.account.dto.BalanceResponse;
import com.bank.app.account.dto.CashOperationRequest;
import com.bank.app.account.dto.CashOperationResponse;
import com.bank.app.account.dto.CreateAccountRequest;
import com.bank.app.account.dto.FlagAccountRequest;
import com.bank.app.account.dto.RiskContextResponse;
import com.bank.app.account.entity.Account;
import com.bank.app.account.entity.CashOperation;
import com.bank.app.account.entity.ProcessedEvent;
import com.bank.app.account.enums.AccountStatus;
import com.bank.app.account.enums.CashOperationStatus;
import com.bank.app.account.enums.CashOperationType;
import com.bank.app.account.kafka.AccountEventProducer;
import com.bank.app.account.repository.AccountRepository;
import com.bank.app.account.repository.CashOperationRepository;
import com.bank.app.account.repository.ProcessedEventRepository;
import com.bank.app.auth.JwtAuthFilter.JwtPrincipal;

import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class AccountService {

  private final ProcessedEventRepository processedEventRepository;
  private final AccountRepository accountRepository;
  private final AccountEventProducer eventProducer;
  private final CashOperationRepository cashOperationRepository;

  @Transactional
  public AccountDetails createAccount(CreateAccountRequest request, UUID userId) {
    var cardNumber = request.cardNumber().replace(" ", "");
    if (cardNumber.length() != 16 || !cardNumber.matches("\\d+")) {
      throw new IllegalArgumentException("Card number must be exactly 16 digits");
    }
    if (accountRepository.findByCardNumber(cardNumber).isPresent()) {
      throw new IllegalArgumentException("Card number already in use");
    }

    var account = new Account();
    account.setName(request.name());
    account.setCardNumber(cardNumber);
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
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));
    return AccountDetails.fromAccount(account);
  }

  @Transactional(readOnly = true)
  public BalanceResponse getBalance(UUID id, UUID userId) {

    var account = accountRepository.findByIdAndUserId(id, userId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));
    return new BalanceResponse(account.getId(), account.getBalance());
  }

  @Transactional(readOnly = true)
  public AccountUserIdResponse getUserId(UUID accountId) {
    var account = accountRepository.findById(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));
    return new AccountUserIdResponse(account.getId(), account.getUserId());
  }

  @Transactional(readOnly = true)
  public List<AccountDetails> getAccountsByUser(UUID userId) {
    return accountRepository.findAllByUserId(userId).stream()
        .map(AccountDetails::fromAccount)
        .toList();
  }

  @Transactional(readOnly = true)
  public AccountCardResponse getAccountIdByCardNumber(String cardNumber) {
    var cleaned = cardNumber.replace(" ", "");
    var account = accountRepository.findByCardNumber(cleaned)
        .orElseThrow(() -> new IllegalArgumentException("No account found with this card number"));
    return new AccountCardResponse(account.getId());
  }

  @Transactional
  public void debit(UUID accountId, BigDecimal amount, UUID transferId) {
    Optional<ProcessedEvent> processedEvent = processedEventRepository.findById(String.format("%s:debit", transferId));
    if (!processedEvent.isEmpty()) {
      return;
    }

    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("Debit amount must be positive");
    }

    var account = accountRepository.findByIdWithLocking(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));

    if (account.getStatus() != AccountStatus.ACTIVE) {
      var reason = "Account is " + account.getStatus().name().toLowerCase().replace('_', ' ');
      eventProducer.publishDebitFailed(accountId, transferId, reason);
      throw new IllegalStateException(reason);
    }

    if (account.getBalance().compareTo(amount) < 0) {
      eventProducer.publishDebitFailed(accountId, transferId, "Insufficient funds");
      throw new IllegalStateException("Insufficient funds");
    }

    account.setBalance(account.getBalance().subtract(amount));
    accountRepository.save(account);

    processedEventRepository.save(new ProcessedEvent(String.format("%s:debit", transferId), Instant.now()));
    eventProducer.publishDebitCompleted(accountId, transferId, account.getBalance());
  }

  @Transactional
  public void credit(UUID accountId, BigDecimal amount, UUID transferId) {
    Optional<ProcessedEvent> processedEvent = processedEventRepository.findById(String.format("%s:credit", transferId));
    if (!processedEvent.isEmpty()) {
      return;
    }
    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("Credit amount must be positive");
    }

    var account = accountRepository.findByIdWithLocking(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));

    if (account.getStatus() == AccountStatus.CLOSED) {
      eventProducer.publishCreditFailed(accountId, transferId, "Account is closed");
      throw new IllegalStateException("Account is closed");
    }

    account.setBalance(account.getBalance().add(amount));
    accountRepository.save(account);

    processedEventRepository.save(new ProcessedEvent(String.format("%s:credit", transferId), Instant.now()));
    eventProducer.publishCreditCompleted(accountId, transferId, account.getBalance());
  }

  @Transactional
  public void reverseDebit(UUID accountId, BigDecimal amount, UUID transferId) {
    Optional<ProcessedEvent> processedEvent = processedEventRepository
        .findById(String.format("%s:reverse-debit", transferId));
    if (!processedEvent.isEmpty()) {
      return;
    }
    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("Credit amount must be positive");
    }

    var account = accountRepository.findByIdWithLocking(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));

    if (account.getStatus() == AccountStatus.CLOSED) {
      eventProducer.publishReversalFailed(accountId, transferId, "Reversal Failed, please contact customer support ");
      throw new IllegalStateException("Account is closed");
    }

    account.setBalance(account.getBalance().add(amount));
    accountRepository.save(account);

    processedEventRepository.save(new ProcessedEvent(String.format("%s:reverse-debit", transferId), Instant.now()));
    eventProducer.publishReversalCompleted(accountId, transferId, account.getBalance());
  }

  @Transactional
  public CashOperationResponse deposit(UUID accountId, CashOperationRequest request) {
    if (request.idempotencyKey() != null) {
      var existing = cashOperationRepository.findByIdempotencyKey(request.idempotencyKey());
      if (existing.isPresent()) {
        return CashOperationResponse.fromEntity(existing.get());
      }
    }

    var operationId = UUID.randomUUID();

    var operation = new CashOperation();
    operation.setAccountId(accountId);
    operation.setType(CashOperationType.DEPOSIT);
    operation.setAmount(request.amount());
    operation.setIdempotencyKey(request.idempotencyKey());

    try {
      credit(accountId, request.amount(), operationId);
      operation.setStatus(CashOperationStatus.COMPLETED);
    } catch (IllegalStateException e) {
      operation.setStatus(CashOperationStatus.FAILED);
      operation.setFailureReason(e.getMessage());
    }

    var saved = cashOperationRepository.save(operation);
    if (saved.getStatus() == CashOperationStatus.COMPLETED) {
      eventProducer.publishCashDeposited(accountId, operationId, request.amount());
    }
    return CashOperationResponse.fromEntity(saved);
  }

  @Transactional
  public CashOperationResponse withdraw(UUID accountId, CashOperationRequest request) {
    if (request.idempotencyKey() != null) {
      var existing = cashOperationRepository.findByIdempotencyKey(request.idempotencyKey());
      if (existing.isPresent()) {
        return CashOperationResponse.fromEntity(existing.get());
      }
    }

    var operationId = UUID.randomUUID();

    var operation = new CashOperation();
    operation.setAccountId(accountId);
    operation.setType(CashOperationType.WITHDRAWAL);
    operation.setAmount(request.amount());
    operation.setIdempotencyKey(request.idempotencyKey());

    try {
      debit(accountId, request.amount(), operationId);
      operation.setStatus(CashOperationStatus.COMPLETED);
    } catch (IllegalStateException e) {
      operation.setStatus(CashOperationStatus.FAILED);
      operation.setFailureReason(e.getMessage());
    }

    var saved = cashOperationRepository.save(operation);
    if (saved.getStatus() == CashOperationStatus.COMPLETED) {
      eventProducer.publishCashWithdrawn(accountId, operationId, request.amount());
    }
    return CashOperationResponse.fromEntity(saved);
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

  @Transactional(readOnly = true)
  public RiskContextResponse getRiskContext(UUID accountId) {
    var account = findAccount(accountId);
    return new RiskContextResponse(account.getId(), account.getStatus(), account.getBalance(),
        account.getCreatedAt());
  }

  @Transactional
  public void flagAccount(UUID accountId, FlagAccountRequest request) {
    var account = accountRepository.findByIdWithLocking(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));

    if (account.getStatus() != AccountStatus.ACTIVE) {
      return;
    }

    account.setStatus(AccountStatus.UNDER_REVIEW);
    account.setReviewReason(request.reason());
    account.setFlaggedAt(Instant.now());
    account.setFlaggedByTransferId(request.transferId());
    accountRepository.save(account);
  }

  @Transactional(readOnly = true)
  public AdminAccountResponse getAdminAccount(UUID accountId) {
    return AdminAccountResponse.fromAccount(findAccount(accountId));
  }

  @Transactional(readOnly = true)
  public Page<AdminAccountResponse> searchAccounts(AccountStatus status, String q, Pageable pageable) {
    var nameQuery = q == null || q.isBlank() ? null : q.trim();
    var cardQuery = nameQuery == null ? null : digitsOnly(nameQuery);
    return accountRepository.search(status, nameQuery, cardQuery, pageable)
        .map(AdminAccountResponse::fromAccount);
  }

  @Transactional
  public AdminAccountResponse clearReview(UUID accountId) {
    var account = accountRepository.findByIdWithLocking(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));

    if (account.getStatus() != AccountStatus.UNDER_REVIEW) {
      throw new IllegalStateException("Account is not under review");
    }

    account.setStatus(AccountStatus.ACTIVE);
    clearReviewFields(account);
    return AdminAccountResponse.fromAccount(accountRepository.save(account));
  }

  @Transactional
  public AdminAccountResponse adminFreeze(UUID accountId) {
    var account = accountRepository.findByIdWithLocking(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));

    if (account.getStatus() != AccountStatus.ACTIVE && account.getStatus() != AccountStatus.UNDER_REVIEW) {
      throw new IllegalStateException(
          "Cannot freeze account with status " + account.getStatus().name().toLowerCase());
    }

    account.setStatus(AccountStatus.FROZEN);
    return AdminAccountResponse.fromAccount(accountRepository.save(account));
  }

  @Transactional
  public AdminAccountResponse adminUnfreeze(UUID accountId) {
    var account = accountRepository.findByIdWithLocking(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));

    if (account.getStatus() != AccountStatus.FROZEN) {
      throw new IllegalStateException("Account is not frozen");
    }

    account.setStatus(AccountStatus.ACTIVE);
    clearReviewFields(account);
    return AdminAccountResponse.fromAccount(accountRepository.save(account));
  }

  private Account findAccount(UUID accountId) {
    return accountRepository.findById(accountId)
        .orElseThrow(() -> new IllegalArgumentException("Account not found"));
  }

  private static String digitsOnly(String value) {
    var digits = value.replaceAll("\\D", "");
    return digits.isEmpty() ? null : digits;
  }

  private static void clearReviewFields(Account account) {
    account.setReviewReason(null);
    account.setFlaggedAt(null);
    account.setFlaggedByTransferId(null);
  }
}
