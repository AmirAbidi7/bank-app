package com.bank.app.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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

import com.bank.app.account.dto.AccountDetails;
import com.bank.app.account.dto.BalanceResponse;
import com.bank.app.account.dto.CreateAccountRequest;
import com.bank.app.account.entity.Account;
import com.bank.app.account.entity.ProcessedEvent;
import com.bank.app.account.enums.AccountStatus;
import com.bank.app.account.kafka.AccountEventProducer;
import com.bank.app.account.repository.AccountRepository;
import com.bank.app.account.repository.ProcessedEventRepository;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

  @Mock
  private AccountRepository accountRepository;

  @Mock
  private AccountEventProducer eventProducer;

  @Mock
  private ProcessedEventRepository processedEventRepository;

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
    activeAccount.setName("Checking");
    activeAccount.setCardNumber("4242424242424242");
    activeAccount.setStatus(AccountStatus.ACTIVE);
    activeAccount.setBalance(new BigDecimal("100.00"));
  }

  // -------------------------------------------------------
  // 1. createAccount
  // -------------------------------------------------------

  @Test
  void createAccount_withInitialBalance_setsBalanceAndActiveStatus() {
    var request = new CreateAccountRequest("Checking", "4242424242424242", 12, 30, new BigDecimal("50.00"), "12345678");
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AccountDetails result = accountService.createAccount(request, userId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo("50.00");
    assertThat(captor.getValue().getStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(captor.getValue().getUserId()).isEqualTo(userId);
  }

  @Test
  void createAccount_withNullInitialBalance_defaultsToZero() {
    var request = new CreateAccountRequest("Savings", "4242424242424242", 12, 30, null, "12345678");
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.createAccount(request, userId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void createAccount_saveInvokedExactlyOnce() {
    var request = new CreateAccountRequest("Checking", "4242424242424242", 12, 30, BigDecimal.ZERO, "12345678");
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.createAccount(request, userId);

    verify(accountRepository, times(1)).save(any());
  }

  @Test
  void createAccount_returnedDtoFieldsMatchEntity() {
    var request = new CreateAccountRequest("Checking", "4242424242424242", 12, 30, new BigDecimal("50.00"), "12345678");
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AccountDetails result = accountService.createAccount(request, userId);

    assertThat(result.name()).isEqualTo("Checking");
    assertThat(result.cardNumber()).isEqualTo("424");
    assertThat(result.balance()).isEqualByComparingTo("50.00");
    assertThat(result.status()).isEqualTo(AccountStatus.ACTIVE);
  }

  // -------------------------------------------------------
  // 2. getAccountById
  // -------------------------------------------------------

  @Test
  void getAccountById_found_returnsDetails() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(activeAccount));

    AccountDetails result = accountService.getAccountById(accountId, userId);

    assertThat(result.id()).isEqualTo(accountId);
  }

  @Test
  void getAccountById_notFoundOrWrongUser_throws() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.getAccountById(accountId, userId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found or access denied");
  }

  // -------------------------------------------------------
  // 3. getBalance
  // -------------------------------------------------------

  @Test
  void getBalance_found_returnsBalanceResponse() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(activeAccount));

    BalanceResponse result = accountService.getBalance(accountId, userId);

    assertThat(result.accountId()).isEqualTo(accountId);
    assertThat(result.balance()).isEqualByComparingTo("100.00");
  }

  @Test
  void getBalance_notFoundOrWrongUser_throws() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.getBalance(accountId, userId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found or access denied");
  }

  // -------------------------------------------------------
  // 4. getAccountsByUser
  // -------------------------------------------------------

  @Test
  void getAccountsByUser_multipleAccounts_returnsAllMapped() {
    var second = new Account();
    second.setId(UUID.randomUUID());
    second.setUserId(userId);
    second.setCardNumber("4242424242424242");
    second.setName("Savings");
    second.setBalance(new BigDecimal("10.00"));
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

  // -------------------------------------------------------
  // 5. debit
  // -------------------------------------------------------

  @Test
  void debit_happyPath_reducesBalanceAndPublishesCompleted() {
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.debit(accountId, new BigDecimal("30.00"), transferId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo("70.00");
    verify(eventProducer).publishDebitCompleted(eq(accountId), eq(transferId), eq(new BigDecimal("70.00")));
    ArgumentCaptor<ProcessedEvent> eventCaptor = ArgumentCaptor.forClass(ProcessedEvent.class);
    verify(processedEventRepository).save(eventCaptor.capture());
    assertThat(eventCaptor.getValue().getKey()).isEqualTo(transferId + ":debit");
  }

  @Test
  void debit_zeroAmount_throwsAndTouchesNothing() {
    assertThatThrownBy(() -> accountService.debit(accountId, BigDecimal.ZERO, transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must be positive");

    verifyNoInteractions(accountRepository, eventProducer);
  }

  @Test
  void debit_negativeAmount_throws() {
    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("-10.00"), transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must be positive");
  }

  @Test
  void debit_accountNotFound_throws() {
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found");
  }

  @Test
  void debit_frozenAccount_throwsAndPublishesFailed() {
    activeAccount.setStatus(AccountStatus.FROZEN);
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    verify(eventProducer).publishDebitFailed(eq(accountId), eq(transferId), contains("frozen"));
    verify(accountRepository, never()).save(any());
    verify(processedEventRepository, never()).save(any());
  }

  @Test
  void debit_closedAccount_throwsAndPublishesFailed() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    verify(eventProducer).publishDebitFailed(eq(accountId), eq(transferId), contains("closed"));
    verify(accountRepository, never()).save(any());
    verify(processedEventRepository, never()).save(any());
  }

  @Test
  void debit_insufficientFunds_throwsAndPublishesFailed() {
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("150.00"), transferId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Insufficient funds");

    verify(eventProducer).publishDebitFailed(eq(accountId), eq(transferId), contains("Insufficient"));
    verify(accountRepository, never()).save(any());
    verify(processedEventRepository, never()).save(any());
  }

  @Test
  void debit_amountEqualsBalance_resultsInZeroBalance() {
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.debit(accountId, new BigDecimal("100.00"), transferId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void debit_alreadyProcessed_isNoOpAndSkipsLockedLookup() {
    when(processedEventRepository.findById(transferId + ":debit"))
        .thenReturn(Optional.of(new ProcessedEvent(transferId + ":debit", null)));

    accountService.debit(accountId, new BigDecimal("10.00"), transferId);

    verify(accountRepository, never()).findByIdWithLocking(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void debit_failure_doesNotMarkEventProcessed() {
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.debit(accountId, new BigDecimal("150.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    verify(processedEventRepository, never()).save(any());
  }

  // -------------------------------------------------------
  // 6. credit
  // -------------------------------------------------------

  @Test
  void credit_happyPath_increasesBalanceAndPublishesCompleted() {
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.credit(accountId, new BigDecimal("30.00"), transferId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo("130.00");
    verify(eventProducer).publishCreditCompleted(eq(accountId), eq(transferId), eq(new BigDecimal("130.00")));
    ArgumentCaptor<ProcessedEvent> eventCaptor = ArgumentCaptor.forClass(ProcessedEvent.class);
    verify(processedEventRepository).save(eventCaptor.capture());
    assertThat(eventCaptor.getValue().getKey()).isEqualTo(transferId + ":credit");
  }

  @Test
  void credit_zeroAmount_throws() {
    assertThatThrownBy(() -> accountService.credit(accountId, BigDecimal.ZERO, transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must be positive");
  }

  @Test
  void credit_negativeAmount_throws() {
    assertThatThrownBy(() -> accountService.credit(accountId, new BigDecimal("-10.00"), transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must be positive");
  }

  @Test
  void credit_accountNotFound_throws() {
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.credit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found");
  }

  @Test
  void credit_closedAccount_throwsAndPublishesFailed() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.credit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("closed");

    verify(eventProducer).publishCreditFailed(eq(accountId), eq(transferId), contains("closed"));
    verify(accountRepository, never()).save(any());
  }

  @Test
  void credit_frozenAccount_succeeds() {
    activeAccount.setStatus(AccountStatus.FROZEN);
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.credit(accountId, new BigDecimal("10.00"), transferId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo("110.00");
    verify(eventProducer).publishCreditCompleted(eq(accountId), eq(transferId), eq(new BigDecimal("110.00")));
  }

  @Test
  void credit_alreadyProcessed_isNoOp() {
    when(processedEventRepository.findById(transferId + ":credit"))
        .thenReturn(Optional.of(new ProcessedEvent(transferId + ":credit", null)));

    accountService.credit(accountId, new BigDecimal("10.00"), transferId);

    verify(accountRepository, never()).findByIdWithLocking(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void credit_failure_doesNotMarkEventProcessed() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.credit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    verify(processedEventRepository, never()).save(any());
  }

  // -------------------------------------------------------
  // 7. reverseDebit
  // -------------------------------------------------------

  @Test
  void reverseDebit_happyPath_increasesBalanceAndPublishesCompleted() {
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    accountService.reverseDebit(accountId, new BigDecimal("30.00"), transferId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getBalance()).isEqualByComparingTo("130.00");
    verify(eventProducer).publishReversalCompleted(eq(accountId), eq(transferId), eq(new BigDecimal("130.00")));
    ArgumentCaptor<ProcessedEvent> eventCaptor = ArgumentCaptor.forClass(ProcessedEvent.class);
    verify(processedEventRepository).save(eventCaptor.capture());
    assertThat(eventCaptor.getValue().getKey()).isEqualTo(transferId + ":reverse-debit");
  }

  @Test
  void reverseDebit_zeroAmount_throws() {
    assertThatThrownBy(() -> accountService.reverseDebit(accountId, BigDecimal.ZERO, transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must be positive");
  }

  @Test
  void reverseDebit_negativeAmount_throws() {
    assertThatThrownBy(() -> accountService.reverseDebit(accountId, new BigDecimal("-10.00"), transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must be positive");
  }

  @Test
  void reverseDebit_accountNotFound_throws() {
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.reverseDebit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found");
  }

  @Test
  void reverseDebit_closedAccount_throwsAndPublishesFailed() {
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(processedEventRepository.findById(anyString())).thenReturn(Optional.empty());
    when(accountRepository.findByIdWithLocking(accountId)).thenReturn(Optional.of(activeAccount));

    assertThatThrownBy(() -> accountService.reverseDebit(accountId, new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("closed");

    verify(eventProducer).publishReversalFailed(eq(accountId), eq(transferId), contains("customer support"));
    verify(accountRepository, never()).save(any());
  }

  @Test
  void reverseDebit_alreadyProcessed_isNoOp() {
    when(processedEventRepository.findById(transferId + ":reverse-debit"))
        .thenReturn(Optional.of(new ProcessedEvent(transferId + ":reverse-debit", null)));

    accountService.reverseDebit(accountId, new BigDecimal("10.00"), transferId);

    verify(accountRepository, never()).findByIdWithLocking(any());
    verifyNoInteractions(eventProducer);
  }

  // -------------------------------------------------------
  // 8. freezeAccount
  // -------------------------------------------------------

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
  void freezeAccount_alreadyFrozen_succeeds() {
    activeAccount.setStatus(AccountStatus.FROZEN);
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

  @Test
  void freezeAccount_notFound_throws() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.freezeAccount(accountId, userId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found or access denied");
  }

  // -------------------------------------------------------
  // 9. closeAccount
  // -------------------------------------------------------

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

  @Test
  void closeAccount_alreadyClosed_succeeds() {
    activeAccount.setBalance(BigDecimal.ZERO);
    activeAccount.setStatus(AccountStatus.CLOSED);
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(activeAccount));
    when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

    AccountDetails result = accountService.closeAccount(accountId, userId);

    ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);
    verify(accountRepository).save(captor.capture());
    assertThat(captor.getValue().getStatus()).isEqualTo(AccountStatus.CLOSED);
  }

  @Test
  void closeAccount_notFound_throws() {
    when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> accountService.closeAccount(accountId, userId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not found or access denied");
  }
}
