package com.bank.app.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.bank.app.account.dto.AccountDetails;
import com.bank.app.account.dto.AccountUserIdResponse;
import com.bank.app.account.dto.AdminAccountResponse;
import com.bank.app.account.dto.BalanceResponse;
import com.bank.app.account.dto.CreateAccountRequest;
import com.bank.app.account.dto.FlagAccountRequest;
import com.bank.app.account.dto.RiskContextResponse;
import java.time.Instant;

import com.bank.app.account.dto.CashOperationRequest;
import com.bank.app.account.dto.CashOperationResponse;
import com.bank.app.account.entity.Account;
import com.bank.app.account.entity.CashOperation;
import com.bank.app.account.entity.ProcessedEvent;
import com.bank.app.account.enums.AccountStatus;
import com.bank.app.account.enums.CashOperationStatus;
import com.bank.app.account.kafka.AccountEventProducer;
import com.bank.app.account.repository.AccountRepository;
import com.bank.app.account.repository.CashOperationRepository;
import com.bank.app.account.repository.ProcessedEventRepository;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

  @Mock
  private AccountRepository accountRepository;

  @Mock
  private AccountEventProducer eventProducer;

  @Mock
  private ProcessedEventRepository processedEventRepository;

  @Mock
  private CashOperationRepository cashOperationRepository;

  @InjectMocks
  private AccountService accountService;

  private UUID accountId;
  private UUID userId;
  private UUID transferId;
  private Account activeAccount;

  @BeforeEach
  void setUp() {
    accountId = UUID.randomUUID();
    userId = UUID.randomUUID();
    transferId = UUID.randomUUID();

    activeAccount = new Account();
    activeAccount.setId(accountId);
    activeAccount.setUserId(userId);
    activeAccount.setStatus(AccountStatus.ACTIVE);
    activeAccount.setBalance(new BigDecimal("100.00"));
    activeAccount.setCardNumber("4242424242424242");
  }

  private void stubDebitNotProcessed() {
    lenient().when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.empty());
  }

  private void stubCreditNotProcessed() {
    lenient().when(processedEventRepository.findById(transferId + ":credit")).thenReturn(Optional.empty());
  }

  private void stubReverseNotProcessed() {
    lenient().when(processedEventRepository.findById(transferId + ":reverse-debit")).thenReturn(Optional.empty());
  }

  // ──────────────────────────────────────────────
  // 1. createAccount
  // ──────────────────────────────────────────────

  @Test
  void createAccount_withInitialBalance_setsBalanceAndActiveStatus() {
    var request = new CreateAccountRequest("Checking", "4242424242424242", 12, 30, new BigDecimal("50.00"),
        "12345678");
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AccountDetails result = accountService.createAccount(request, userId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo("50.00");
    assertThat(captor.getValue().getStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(captor.getValue().getUserId()).isEqualTo(userId);
    assertThat(captor.getValue().getUserId()).isEqualTo(userId);
  }

  @Test
  void createAccount_withNullInitialBalance_defaultsToZero() {
    var request = new CreateAccountRequest("Savings", "4242424242424242", 12, 30, null,
        "12345678");
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.createAccount(request, userId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  // ──────────────────────────────────────────────
  // 2. getAccountById
  // ──────────────────────────────────────────────

  @Test
  void getAccountById_found_returnsDetails() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(activeAccount));

    AccountDetails result = accountService.getAccountById(accountId, userId);

    assertThat(result.id()).isEqualTo(accountId);
  }

  @Test
  void getAccountById_notFound_throws() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.getAccountById(accountId, userId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found");
  }

  // ──────────────────────────────────────────────
  // 3. getBalance
  // ──────────────────────────────────────────────

  @Test
  void getBalance_found_returnsResponse() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(activeAccount));

    BalanceResponse result = accountService.getBalance(accountId, userId);

    assertThat(result.accountId()).isEqualTo(accountId);
    assertThat(result.balance()).isEqualByComparingTo("100.00");
  }

  @Test
  void getBalance_notFound_throws() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.getBalance(accountId, userId))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ──────────────────────────────────────────────
  // 4. getAccountsByUser
  // ──────────────────────────────────────────────

  @Test
  void getAccountsByUser_multipleAccounts_returnsAllMapped() {
    var second = new Account();
    second.setId(UUID.randomUUID());
    second.setUserId(userId);
    second.setBalance(new BigDecimal("10.00"));
    second.setCardNumber("4242424242424242");
    when(accountRepository.findAllByUserId(userId)).thenReturn(List.of(activeAccount, second));

    List<AccountDetails> result = accountService.getAccountsByUser(userId);

    assertThat(result).hasSize(2);
  }

  @Test
  void getAccountsByUser_noAccounts_returnsEmptyList() {
    when(accountRepository.findAllByUserId(userId)).thenReturn(List.of());

    List<AccountDetails> result = accountService.getAccountsByUser(userId);

    assertThat(result).isEmpty();
  }

  // ──────────────────────────────────────────────
  // 5. getUserId
  // ──────────────────────────────────────────────

  @Test
  void getUserId_found_returnsUserIdResponse() {
    when(accountRepository.findById(accountId)).thenReturn(Optional.of(activeAccount));

    AccountUserIdResponse result = accountService.getUserId(accountId);

    assertThat(result.accountId()).isEqualTo(accountId);
    assertThat(result.userId()).isEqualTo(activeAccount.getUserId());
  }

  @Test
  void getUserId_notFound_throws() {
    when(accountRepository.findById(accountId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.getUserId(accountId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found");
  }

  // ──────────────────────────────────────────────
  // 6. debit
  // ──────────────────────────────────────────────

  @Test
  void debit_happyPath_reducesBalanceAndPublishesCompleted() {
    when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.debit(accountId, new BigDecimal("30.00"), transferId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo("70.00");
    verify(eventProducer).publishDebitCompleted(eq(accountId), eq(transferId), eq(new BigDecimal("70.00")));
    verify(processedEventRepository).save(argThat(pe -> pe.getKey().equals(transferId + ":debit")));
  }

  @Test
  void debit_zeroAmount_throwsAndTouchesNothing() {
    assertThatThrownBy(() -> accountService.debit(accountId, BigDecimal.ZERO, transferId))
        .isInstanceOf(IllegalArgumentException.class);

    verifyNoInteractions(accountRepository, eventProducer);
  }

  @Test
  void debit_negativeAmount_throws() {
    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("-10.00"), transferId))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void debit_accountNotFound_throws() {
    when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found");
  }

  @Test
  void debit_frozenAccount_throwsAndPublishesFailed() {
    activeAccount.setStatus(AccountStatus.FROZEN);
    when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    verify(eventProducer).publishDebitFailed(eq(accountId), eq(transferId), contains("frozen"));
    verify(accountRepository, never()).save(any());
  }

  @Test
  void debit_closedAccount_throwsAndPublishesFailed() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    verify(eventProducer).publishDebitFailed(eq(accountId), eq(transferId), contains("closed"));
  }

  @Test
  void debit_insufficientFunds_throwsAndPublishesFailed() {
    when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("150.00"), transferId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Insufficient funds");

    verify(eventProducer).publishDebitFailed(eq(accountId), eq(transferId), contains("Insufficient"));
    verify(accountRepository, never()).save(any());
  }

  @Test
  void debit_amountEqualsBalance_resultsInZeroBalance() {
    when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.debit(accountId, new BigDecimal("100.00"), transferId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void debit_alreadyProcessed_isNoOpAndSkipsLockedLookup() {
    when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.of(new ProcessedEvent(transferId + ":debit", Instant.now())));

    accountService.debit(accountId, new BigDecimal("10.00"), transferId);

    verify(accountRepository, never()).findByIdWithLocking(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void debit_failure_doesNotMarkEventProcessed() {
    when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("150.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    verify(processedEventRepository, never()).save(any());
  }

  // ──────────────────────────────────────────────
  // 7. credit
  // ──────────────────────────────────────────────

  @Test
  void credit_happyPath_increasesBalanceAndPublishesCompleted() {
    when(processedEventRepository.findById(transferId + ":credit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.credit(accountId, new BigDecimal("30.00"), transferId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo("130.00");
    verify(eventProducer).publishCreditCompleted(eq(accountId), eq(transferId), eq(new BigDecimal("130.00")));
  }

  @Test
  void credit_zeroAmount_throws() {
    assertThatThrownBy(() -> accountService.credit(accountId, BigDecimal.ZERO, transferId))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void credit_closedAccount_throwsAndPublishesFailed() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(processedEventRepository.findById(transferId + ":credit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.credit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    verify(eventProducer).publishCreditFailed(eq(accountId), eq(transferId), contains("closed"));
  }

  @Test
  void credit_frozenAccount_succeeds() {
    activeAccount.setStatus(AccountStatus.FROZEN);
    when(processedEventRepository.findById(transferId + ":credit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.credit(accountId, new BigDecimal("10.00"), transferId);

    verify(eventProducer).publishCreditCompleted(eq(accountId), eq(transferId), eq(new BigDecimal("110.00")));
  }

  @Test
  void credit_alreadyProcessed_isNoOp() {
    when(processedEventRepository.findById(transferId + ":credit")).thenReturn(Optional.of(new ProcessedEvent(transferId + ":credit", Instant.now())));

    accountService.credit(accountId, new BigDecimal("10.00"), transferId);

    verify(accountRepository, never()).findByIdWithLocking(any());
  }

  // ──────────────────────────────────────────────
  // 8. reverseDebit
  // ──────────────────────────────────────────────

  @Test
  void reverseDebit_happyPath_increasesBalanceAndPublishes() {
    when(processedEventRepository.findById(transferId + ":reverse-debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.reverseDebit(accountId, new BigDecimal("30.00"), transferId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo("130.00");
    verify(eventProducer).publishReversalCompleted(eq(accountId), eq(transferId), eq(new BigDecimal("130.00")));
  }

  @Test
  void reverseDebit_closedAccount_throwsAndPublishesFailed() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(processedEventRepository.findById(transferId + ":reverse-debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.reverseDebit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    verify(eventProducer).publishReversalFailed(eq(accountId), eq(transferId), contains("customer support"));
  }

  // ──────────────────────────────────────────────
  // 9. freezeAccount
  // ──────────────────────────────────────────────

  @Test
  void freezeAccount_active_becomesFrozen() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AccountDetails result = accountService.freezeAccount(accountId, userId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getStatus()).isEqualTo(AccountStatus.FROZEN);
  }

  @Test
  void freezeAccount_closedAccount_throws() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.freezeAccount(accountId, userId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Cannot freeze a closed account");
  }

  // ──────────────────────────────────────────────
  // 10. closeAccount
  // ──────────────────────────────────────────────

  @Test
  void closeAccount_zeroBalance_succeeds() {
    activeAccount.setBalance(BigDecimal.ZERO);
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AccountDetails result = accountService.closeAccount(accountId, userId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getStatus()).isEqualTo(AccountStatus.CLOSED);
  }

  @Test
  void closeAccount_nonZeroBalance_throws() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.closeAccount(accountId, userId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("non-zero balance");
  }

  // ──────────────────────────────────────────────
  // 11. deposit
  // ──────────────────────────────────────────────

  @Test
  void deposit_happyPath_creditsAndPublishesCashDeposited() {
    var request = new CashOperationRequest(new BigDecimal("50.00"), null);
    when(processedEventRepository.findById(any())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
    when(cashOperationRepository.save(any(CashOperation.class))).thenAnswer(inv -> {
      var op = inv.getArgument(0, CashOperation.class);
      op.setId(UUID.randomUUID());
      return op;
    });

    var result = accountService.deposit(accountId, request);

    assertThat(result.status()).isEqualTo(CashOperationStatus.COMPLETED);
    assertThat(activeAccount.getBalance()).isEqualByComparingTo("150.00");
    verify(eventProducer).publishCashDeposited(eq(accountId), any(), eq(new BigDecimal("50.00")));
  }

  @Test
  void deposit_closedAccount_setsFailedStatus() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    var request = new CashOperationRequest(new BigDecimal("50.00"), null);
    when(processedEventRepository.findById(any())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(cashOperationRepository.save(any(CashOperation.class))).thenAnswer(inv -> {
      var op = inv.getArgument(0, CashOperation.class);
      op.setId(UUID.randomUUID());
      return op;
    });

    var result = accountService.deposit(accountId, request);

    assertThat(result.status()).isEqualTo(CashOperationStatus.FAILED);
    assertThat(result.failureReason()).contains("closed");
    verify(eventProducer, never()).publishCashDeposited(any(), any(), any());
  }

  @Test
  void deposit_frozenAccount_succeeds() {
    activeAccount.setStatus(AccountStatus.FROZEN);
    var request = new CashOperationRequest(new BigDecimal("25.00"), null);
    when(processedEventRepository.findById(any())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
    when(cashOperationRepository.save(any(CashOperation.class))).thenAnswer(inv -> {
      var op = inv.getArgument(0, CashOperation.class);
      op.setId(UUID.randomUUID());
      return op;
    });

    var result = accountService.deposit(accountId, request);

    assertThat(result.status()).isEqualTo(CashOperationStatus.COMPLETED);
    assertThat(activeAccount.getBalance()).isEqualByComparingTo("125.00");
  }

  @Test
  void deposit_withIdempotencyKey_returnsExisting() {
    var request = new CashOperationRequest(new BigDecimal("50.00"), "dup-key");
    var existingOp = new CashOperation();
    existingOp.setId(UUID.randomUUID());
    existingOp.setStatus(CashOperationStatus.COMPLETED);
    existingOp.setAccountId(accountId);
    existingOp.setAmount(new BigDecimal("50.00"));
    when(cashOperationRepository.findByIdempotencyKey("dup-key")).thenReturn(Optional.of(existingOp));

    var result = accountService.deposit(accountId, request);

    assertThat(result.id()).isEqualTo(existingOp.getId());
    verify(accountRepository, never()).findByIdWithLocking(any());
  }

  @Test
  void deposit_idempotencyFailure_returnsCachedFailedResult() {
    var request = new CashOperationRequest(new BigDecimal("50.00"), "dup-fail");
    var existingOp = new CashOperation();
    existingOp.setId(UUID.randomUUID());
    existingOp.setStatus(CashOperationStatus.FAILED);
    existingOp.setFailureReason("Account is closed");
    existingOp.setAccountId(accountId);
    existingOp.setAmount(new BigDecimal("50.00"));
    when(cashOperationRepository.findByIdempotencyKey("dup-fail")).thenReturn(Optional.of(existingOp));

    var result = accountService.deposit(accountId, request);

    assertThat(result.status()).isEqualTo(CashOperationStatus.FAILED);
    assertThat(result.failureReason()).isEqualTo("Account is closed");
  }

  // ──────────────────────────────────────────────
  // 12. withdraw
  // ──────────────────────────────────────────────

  @Test
  void withdraw_happyPath_debitsAndPublishesCashWithdrawn() {
    var request = new CashOperationRequest(new BigDecimal("30.00"), null);
    when(processedEventRepository.findById(any())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
    when(cashOperationRepository.save(any(CashOperation.class))).thenAnswer(inv -> {
      var op = inv.getArgument(0, CashOperation.class);
      op.setId(UUID.randomUUID());
      return op;
    });

    var result = accountService.withdraw(accountId, request);

    assertThat(result.status()).isEqualTo(CashOperationStatus.COMPLETED);
    assertThat(activeAccount.getBalance()).isEqualByComparingTo("70.00");
    verify(eventProducer).publishCashWithdrawn(eq(accountId), any(), eq(new BigDecimal("30.00")));
  }

  @Test
  void withdraw_insufficientFunds_setsFailedStatus() {
    var request = new CashOperationRequest(new BigDecimal("150.00"), null);
    when(processedEventRepository.findById(any())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(cashOperationRepository.save(any(CashOperation.class))).thenAnswer(inv -> {
      var op = inv.getArgument(0, CashOperation.class);
      op.setId(UUID.randomUUID());
      return op;
    });

    var result = accountService.withdraw(accountId, request);

    assertThat(result.status()).isEqualTo(CashOperationStatus.FAILED);
    assertThat(result.failureReason()).contains("Insufficient");
    verify(eventProducer, never()).publishCashWithdrawn(any(), any(), any());
  }

  @Test
  void withdraw_frozenAccount_setsFailedStatus() {
    activeAccount.setStatus(AccountStatus.FROZEN);
    var request = new CashOperationRequest(new BigDecimal("10.00"), null);
    when(processedEventRepository.findById(any())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(cashOperationRepository.save(any(CashOperation.class))).thenAnswer(inv -> {
      var op = inv.getArgument(0, CashOperation.class);
      op.setId(UUID.randomUUID());
      return op;
    });

    var result = accountService.withdraw(accountId, request);

    assertThat(result.status()).isEqualTo(CashOperationStatus.FAILED);
    assertThat(result.failureReason()).contains("frozen");
  }

  @Test
  void withdraw_closedAccount_setsFailedStatus() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    var request = new CashOperationRequest(new BigDecimal("10.00"), null);
    when(processedEventRepository.findById(any())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(cashOperationRepository.save(any(CashOperation.class))).thenAnswer(inv -> {
      var op = inv.getArgument(0, CashOperation.class);
      op.setId(UUID.randomUUID());
      return op;
    });

    var result = accountService.withdraw(accountId, request);
    assertThat(result.status()).isEqualTo(CashOperationStatus.FAILED);
    assertThat(result.failureReason()).contains("closed");
  }

  @Test
  void withdraw_withIdempotencyKey_returnsExisting() {
    var request = new CashOperationRequest(new BigDecimal("30.00"), "withdraw-dup");
    var existingOp = new CashOperation();
    existingOp.setId(UUID.randomUUID());
    existingOp.setStatus(CashOperationStatus.COMPLETED);
    existingOp.setAccountId(accountId);
    existingOp.setAmount(new BigDecimal("30.00"));
    when(cashOperationRepository.findByIdempotencyKey("withdraw-dup")).thenReturn(Optional.of(existingOp));

    var result = accountService.withdraw(accountId, request);

    assertThat(result.id()).isEqualTo(existingOp.getId());
    verify(accountRepository, never()).findByIdWithLocking(any());
  }

  // ──────────────────────────────────────────────
  // 13. risk context
  // ──────────────────────────────────────────────

  @Test
  void getRiskContext_returnsStatusBalanceAndCreatedAt() {
    var createdAt = Instant.parse("2026-01-02T03:04:05Z");
    activeAccount.setCreatedAt(createdAt);
    when(accountRepository.findById(accountId)).thenReturn(Optional.of(activeAccount));

    RiskContextResponse result = accountService.getRiskContext(accountId);

    assertThat(result.accountId()).isEqualTo(accountId);
    assertThat(result.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(result.balance()).isEqualByComparingTo("100.00");
    assertThat(result.createdAt()).isEqualTo(createdAt);
  }

  @Test
  void getRiskContext_notFound_throws() {
    when(accountRepository.findById(accountId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.getRiskContext(accountId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found");
  }

  // ──────────────────────────────────────────────
  // 14. flagAccount
  // ──────────────────────────────────────────────

  @Test
  void flagAccount_active_setsUnderReviewAndStoresFlag() {
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.flagAccount(accountId, new FlagAccountRequest(transferId, "High fraud score", 0.92));

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getStatus()).isEqualTo(AccountStatus.UNDER_REVIEW);
    assertThat(captor.getValue().getReviewReason()).isEqualTo("High fraud score");
    assertThat(captor.getValue().getFlaggedByTransferId()).isEqualTo(transferId);
    assertThat(captor.getValue().getFlaggedAt()).isNotNull();
  }

  @Test
  void flagAccount_alreadyUnderReview_keepsFirstFlag() {
    var firstTime = Instant.parse("2026-01-02T03:04:05Z");
    var firstTransfer = UUID.randomUUID();
    activeAccount.setStatus(AccountStatus.UNDER_REVIEW);
    activeAccount.setReviewReason("first reason");
    activeAccount.setFlaggedAt(firstTime);
    activeAccount.setFlaggedByTransferId(firstTransfer);
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    accountService.flagAccount(accountId, new FlagAccountRequest(transferId, "second reason", 0.99));

    verify(accountRepository, never()).save(any());
    assertThat(activeAccount.getReviewReason()).isEqualTo("first reason");
    assertThat(activeAccount.getFlaggedAt()).isEqualTo(firstTime);
    assertThat(activeAccount.getFlaggedByTransferId()).isEqualTo(firstTransfer);
  }

  @Test
  void flagAccount_frozen_doesNotOverrideStatus() {
    activeAccount.setStatus(AccountStatus.FROZEN);
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    accountService.flagAccount(accountId, new FlagAccountRequest(transferId, "fraud", 0.9));

    verify(accountRepository, never()).save(any());
    assertThat(activeAccount.getStatus()).isEqualTo(AccountStatus.FROZEN);
    assertThat(activeAccount.getReviewReason()).isNull();
  }

  @Test
  void flagAccount_notFound_throws() {
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.flagAccount(accountId, new FlagAccountRequest(transferId, "fraud", 0.9)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found");
  }

  // ──────────────────────────────────────────────
  // 15. clearReview
  // ──────────────────────────────────────────────

  @Test
  void clearReview_underReview_restoresActiveAndClearsFlags() {
    activeAccount.setStatus(AccountStatus.UNDER_REVIEW);
    activeAccount.setReviewReason("fraud");
    activeAccount.setFlaggedAt(Instant.now());
    activeAccount.setFlaggedByTransferId(transferId);
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AdminAccountResponse result = accountService.clearReview(accountId);

    assertThat(result.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(result.reviewReason()).isNull();
    assertThat(result.flaggedAt()).isNull();
    assertThat(result.flaggedByTransferId()).isNull();
  }

  @Test
  void clearReview_active_throwsAndDoesNotSave() {
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.clearReview(accountId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("not under review");

    verify(accountRepository, never()).save(any());
  }

  // ──────────────────────────────────────────────
  // 16. admin freeze / unfreeze
  // ──────────────────────────────────────────────

  @Test
  void adminFreeze_active_becomesFrozen() {
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AdminAccountResponse result = accountService.adminFreeze(accountId);

    assertThat(result.status()).isEqualTo(AccountStatus.FROZEN);
  }

  @Test
  void adminFreeze_underReview_becomesFrozen() {
    activeAccount.setStatus(AccountStatus.UNDER_REVIEW);
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AdminAccountResponse result = accountService.adminFreeze(accountId);

    assertThat(result.status()).isEqualTo(AccountStatus.FROZEN);
  }

  @Test
  void adminFreeze_closed_throws() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.adminFreeze(accountId))
        .isInstanceOf(IllegalStateException.class);

    verify(accountRepository, never()).save(any());
  }

  @Test
  void adminUnfreeze_frozen_becomesActiveAndClearsFlags() {
    activeAccount.setStatus(AccountStatus.FROZEN);
    activeAccount.setReviewReason("fraud");
    activeAccount.setFlaggedAt(Instant.now());
    activeAccount.setFlaggedByTransferId(transferId);
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AdminAccountResponse result = accountService.adminUnfreeze(accountId);

    assertThat(result.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(result.reviewReason()).isNull();
    assertThat(result.flaggedAt()).isNull();
    assertThat(result.flaggedByTransferId()).isNull();
  }

  @Test
  void adminUnfreeze_active_throws() {
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.adminUnfreeze(accountId))
        .isInstanceOf(IllegalStateException.class);

    verify(accountRepository, never()).save(any());
  }

  // ──────────────────────────────────────────────
  // 17. admin account lookup and search
  // ──────────────────────────────────────────────

  @Test
  void getAdminAccount_found_returnsResponseWithMaskedCard() {
    when(accountRepository.findById(accountId)).thenReturn(Optional.of(activeAccount));

    AdminAccountResponse result = accountService.getAdminAccount(accountId);

    assertThat(result.id()).isEqualTo(accountId);
    assertThat(result.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(result.cardNumber()).isEqualTo("4242");
  }

  @Test
  void getAdminAccount_notFound_throws() {
    when(accountRepository.findById(accountId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.getAdminAccount(accountId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found");
  }

  @Test
  void searchAccounts_withStatusAndQuery_passesNormalizedFilters() {
    var pageable = PageRequest.of(0, 20);
    var page = new PageImpl<>(List.of(activeAccount), pageable, 1);
    when(accountRepository.search(AccountStatus.UNDER_REVIEW, "John 4242", "4242", pageable)).thenReturn(page);

    var result = accountService.searchAccounts(AccountStatus.UNDER_REVIEW, " John 4242 ", pageable);

    assertThat(result.getTotalElements()).isEqualTo(1);
    assertThat(result.getContent().get(0).id()).isEqualTo(accountId);
  }

  @Test
  void searchAccounts_blankQueryAndNoStatus_passesNullFilters() {
    var pageable = PageRequest.of(0, 20);
    when(accountRepository.search(null, null, null, pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

    var result = accountService.searchAccounts(null, "   ", pageable);

    assertThat(result).isEmpty();
  }

  // ──────────────────────────────────────────────
  // 18. debit / credit while under review
  // ──────────────────────────────────────────────

  @Test
  void debit_underReview_publishesFailedAndLeavesBalanceUnchanged() {
    activeAccount.setStatus(AccountStatus.UNDER_REVIEW);
    when(processedEventRepository.findById(transferId + ":debit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("under review");

    verify(eventProducer).publishDebitFailed(eq(accountId), eq(transferId), contains("under review"));
    verify(accountRepository, never()).save(any());
    assertThat(activeAccount.getBalance()).isEqualByComparingTo("100.00");
  }

  @Test
  void credit_underReview_succeeds() {
    activeAccount.setStatus(AccountStatus.UNDER_REVIEW);
    when(processedEventRepository.findById(transferId + ":credit")).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.credit(accountId, new BigDecimal("10.00"), transferId);

    verify(eventProducer).publishCreditCompleted(eq(accountId), eq(transferId), eq(new BigDecimal("110.00")));
    assertThat(activeAccount.getBalance()).isEqualByComparingTo("110.00");
  }
}
