package com.bank.app.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.TestPropertySource;

import com.bank.app.account.dto.AccountDetails;
import com.bank.app.account.dto.CreateAccountRequest;
import com.bank.app.account.entity.Account;
import com.bank.app.account.enums.AccountStatus;
import com.bank.app.account.kafka.AccountEventProducer;
import com.bank.app.account.repository.AccountRepository;
import com.bank.app.account.repository.ProcessedEventRepository;

@SpringBootTest
@EmbeddedKafka(
    topics = {
        "debit-completed", "debit-failed",
        "credit-completed", "credit-failed",
        "reversal-completed", "reversal-failed"
    },
    partitions = 1,
    bootstrapServersProperty = "spring.kafka.bootstrap-servers"
)
@TestPropertySource(locations = "classpath:application-integration-test.properties")
class AccountServiceIntegrationTest {

  @Autowired
  private AccountService accountService;

  @Autowired
  private AccountRepository accountRepository;

  @Autowired
  private ProcessedEventRepository processedEventRepository;

  @MockitoSpyBean
  private AccountEventProducer eventProducer;

  private UUID userId;
  private UUID transferId;

  @BeforeEach
  void cleanUp() {
    processedEventRepository.deleteAll();
    accountRepository.deleteAll();
    userId = UUID.randomUUID();
    transferId = UUID.randomUUID();
  }

  private Account persistAccount(UUID userId, String name, BigDecimal balance, AccountStatus status) {
    var account = new Account();
    account.setUserId(userId);
    account.setName(name);
    account.setCardNumber("4242424242424242");
    account.setExpiryMonth(12);
    account.setExpiryYear(30);
    account.setPhoneNumber("12345678");
    account.setEmail("user@example.com");
    account.setBalance(balance);
    account.setStatus(status);
    return accountRepository.save(account);
  }

  // -------------------------------------------------------
  // 1. createAccount
  // -------------------------------------------------------

  @Test
  void createAccount_persistsToDatabase() {
    var request = new CreateAccountRequest("Checking", "4242424242424242", 12, 30, new BigDecimal("50.00"), "user@example.com", "12345678");

    AccountDetails result = accountService.createAccount(request, userId);

    Account loaded = accountRepository.findById(result.id()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("50.00");
    assertThat(loaded.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(loaded.getUserId()).isEqualTo(userId);
  }

  // -------------------------------------------------------
  // 2. debit
  // -------------------------------------------------------

  @Test
  void debit_happyPath_updatesBalanceAndPublishesEvent() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.ACTIVE);

    accountService.debit(account.getId(), new BigDecimal("30.00"), transferId);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("70.00");
    verify(eventProducer).publishDebitCompleted(account.getId(), transferId, new BigDecimal("70.00"));
  }

  @Test
  void debit_insufficientFunds_rollsBackTransaction() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("50.00"), AccountStatus.ACTIVE);

    assertThatThrownBy(() -> accountService.debit(account.getId(), new BigDecimal("100.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("50.00");
    verify(eventProducer).publishDebitFailed(account.getId(), transferId, "Insufficient funds");
  }

  @Test
  void debit_frozenAccount_rollsBackTransaction() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.FROZEN);

    assertThatThrownBy(() -> accountService.debit(account.getId(), new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("100.00");
    assertThat(loaded.getStatus()).isEqualTo(AccountStatus.FROZEN);
    verify(eventProducer).publishDebitFailed(account.getId(), transferId, "Account is frozen");
  }

  @Test
  void debit_closedAccount_rollsBackTransaction() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.CLOSED);

    assertThatThrownBy(() -> accountService.debit(account.getId(), new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("100.00");
  }

  // -------------------------------------------------------
  // 3. credit
  // -------------------------------------------------------

  @Test
  void credit_happyPath_increasesBalanceAndPublishesEvent() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.ACTIVE);

    accountService.credit(account.getId(), new BigDecimal("30.00"), transferId);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("130.00");
    verify(eventProducer).publishCreditCompleted(account.getId(), transferId, new BigDecimal("130.00"));
  }

  @Test
  void credit_closedAccount_rollsBackTransaction() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.CLOSED);

    assertThatThrownBy(() -> accountService.credit(account.getId(), new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("100.00");
    verify(eventProducer).publishCreditFailed(account.getId(), transferId, "Account is closed");
  }

  @Test
  void credit_frozenAccount_succeeds() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.FROZEN);

    accountService.credit(account.getId(), new BigDecimal("10.00"), transferId);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("110.00");
    verify(eventProducer).publishCreditCompleted(account.getId(), transferId, new BigDecimal("110.00"));
  }

  // -------------------------------------------------------
  // 4. reverseDebit
  // -------------------------------------------------------

  @Test
  void reverseDebit_happyPath_increasesBalance() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.ACTIVE);

    accountService.reverseDebit(account.getId(), new BigDecimal("30.00"), transferId);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("130.00");
    verify(eventProducer).publishReversalCompleted(account.getId(), transferId, new BigDecimal("130.00"));
  }

  @Test
  void reverseDebit_closedAccount_rollsBack() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.CLOSED);

    assertThatThrownBy(() -> accountService.reverseDebit(account.getId(), new BigDecimal("10.00"), transferId))
        .isInstanceOf(IllegalStateException.class);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("100.00");
  }

  // -------------------------------------------------------
  // 5. idempotency
  // -------------------------------------------------------

  @Test
  void idempotency_sameTransferId_debitsOnce() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.ACTIVE);

    accountService.debit(account.getId(), new BigDecimal("30.00"), transferId);
    accountService.debit(account.getId(), new BigDecimal("20.00"), transferId);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getBalance()).isEqualByComparingTo("70.00");
    verify(eventProducer, times(1)).publishDebitCompleted(account.getId(), transferId, new BigDecimal("70.00"));
  }

  // -------------------------------------------------------
  // 6. freezeAccount
  // -------------------------------------------------------

  @Test
  void freezeAccount_active_persistsFrozenStatus() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("100.00"), AccountStatus.ACTIVE);

    accountService.freezeAccount(account.getId(), userId);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getStatus()).isEqualTo(AccountStatus.FROZEN);
  }

  // -------------------------------------------------------
  // 7. closeAccount
  // -------------------------------------------------------

  @Test
  void closeAccount_zeroBalance_persistsClosedStatus() {
    Account account = persistAccount(userId, "Checking", BigDecimal.ZERO, AccountStatus.ACTIVE);

    accountService.closeAccount(account.getId(), userId);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getStatus()).isEqualTo(AccountStatus.CLOSED);
  }

  @Test
  void closeAccount_nonZeroBalance_throwsAndLeavesStatusUnchanged() {
    Account account = persistAccount(userId, "Checking", new BigDecimal("50.00"), AccountStatus.ACTIVE);

    assertThatThrownBy(() -> accountService.closeAccount(account.getId(), userId))
        .isInstanceOf(IllegalStateException.class);

    Account loaded = accountRepository.findById(account.getId()).orElseThrow();
    assertThat(loaded.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(loaded.getBalance()).isEqualByComparingTo("50.00");
  }
}
