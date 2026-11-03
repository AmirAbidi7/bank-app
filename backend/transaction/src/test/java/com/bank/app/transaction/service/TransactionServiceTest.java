package com.bank.app.transaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import com.bank.app.transaction.client.AccountClient;
import com.bank.app.transaction.client.FraudClient;
import com.bank.app.transaction.dto.AdminTransferResponse;
import com.bank.app.transaction.dto.CreateTransferRequest;
import com.bank.app.transaction.dto.FlagAccountRequest;
import com.bank.app.transaction.dto.FraudAssessment;
import com.bank.app.transaction.dto.FraudFeatures;
import com.bank.app.transaction.dto.FraudReason;
import com.bank.app.transaction.dto.RiskContextResponse;
import com.bank.app.transaction.dto.TransferResponse;
import com.bank.app.transaction.entity.ProcessedEvent;
import com.bank.app.transaction.entity.Transaction;
import com.bank.app.transaction.enums.TransactionStatus;
import com.bank.app.transaction.event.CreditCompletedEvent;
import com.bank.app.transaction.event.CreditFailedEvent;
import com.bank.app.transaction.event.DebitCompletedEvent;
import com.bank.app.transaction.event.DebitFailedEvent;
import com.bank.app.transaction.kafka.TransactionEventProducer;
import com.bank.app.transaction.repository.ProcessedEventRepository;
import com.bank.app.transaction.repository.TransactionRepository;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

  private static final BigDecimal ABSOLUTE_CAP = new BigDecimal("10000");
  private static final Instant ACCOUNT_CREATED_AT = Instant.parse("2026-01-01T00:00:00Z");

  @Mock
  private TransactionRepository transactionRepository;

  @Mock
  private ProcessedEventRepository processedEventRepository;

  @Mock
  private TransactionEventProducer eventProducer;

  @Mock
  private AccountClient accountClient;

  @Mock
  private FraudClient fraudClient;

  @Mock
  private FraudFeatureBuilder fraudFeatureBuilder;

  private TransactionService transactionService;

  private UUID senderId;
  private UUID recipientId;
  private UUID transferId;
  private BigDecimal amount;
  private FraudFeatures fraudFeatures;

  @BeforeEach
  void setUp() {
    senderId = UUID.randomUUID();
    recipientId = UUID.randomUUID();
    transferId = UUID.randomUUID();
    amount = new BigDecimal("50.00");
    fraudFeatures = new FraudFeatures(
        UUID.randomUUID(), senderId, recipientId, amount,
        new BigDecimal("1000.00"), 30, 12, 3, 1, 2, new BigDecimal("40.00"), true,
        new BigDecimal("500.00"));
    transactionService = new TransactionService(
        transactionRepository, processedEventRepository, eventProducer,
        accountClient, fraudClient, fraudFeatureBuilder, ABSOLUTE_CAP);
  }

  private Transaction pendingTransaction() {
    Transaction t = new Transaction();
    t.setId(transferId);
    t.setSenderID(senderId);
    t.setRecipientID(recipientId);
    t.setAmount(amount);
    t.setTransactionStatus(TransactionStatus.PENDING);
    return t;
  }

  private Transaction blockedTransaction() {
    Transaction t = pendingTransaction();
    t.setTransactionStatus(TransactionStatus.FRAUD_BLOCKED);
    t.setFraudScore(0.93);
    t.setFraudReasons("[{\"code\":\"VELOCITY\",\"message\":\"Too many transfers\"}]");
    t.setFraudModelVersion("model-v1");
    t.setFraudCheckedAt(Instant.parse("2026-03-04T10:15:00Z"));
    return t;
  }

  private RiskContextResponse activeContext(UUID accountId, String balance) {
    return new RiskContextResponse(accountId, "ACTIVE", new BigDecimal(balance), ACCOUNT_CREATED_AT);
  }

  private void stubAccountContexts() {
    when(accountClient.getRiskContext(senderId)).thenReturn(activeContext(senderId, "1000.00"));
    when(accountClient.getRiskContext(recipientId)).thenReturn(activeContext(recipientId, "500.00"));
  }

  private void stubFraudAssessment(FraudAssessment assessment) {
    when(fraudFeatureBuilder.build(any(), any(), any(), any())).thenReturn(fraudFeatures);
    when(fraudClient.score(fraudFeatures)).thenReturn(Optional.of(assessment));
  }

  private void stubFraudServiceUnavailable() {
    when(fraudFeatureBuilder.build(any(), any(), any(), any())).thenReturn(fraudFeatures);
    when(fraudClient.score(fraudFeatures)).thenReturn(Optional.empty());
  }

  private void stubSaveAssignsId() {
    when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
      Transaction t = inv.getArgument(0);
      t.setId(transferId);
      return t;
    });
  }

  private FraudAssessment allowAssessment(double score) {
    return new FraudAssessment("ALLOW", score, 0.4, "model-v1", List.of());
  }

  private FraudAssessment blockAssessment() {
    return new FraudAssessment("BLOCK", 0.93, 0.4, "model-v1", List.of(
        new FraudReason("VELOCITY", "Too many transfers"),
        new FraudReason("BALANCE_DRAIN", "Drains balance")));
  }

  private ListAppender<ILoggingEvent> captureTransactionServiceLogs(Runnable action) {
    var logger = (Logger) LoggerFactory.getLogger(TransactionService.class);
    var appender = new ListAppender<ILoggingEvent>();
    appender.start();
    logger.addAppender(appender);
    boolean additive = logger.isAdditive();
    logger.setAdditive(false);
    try {
      action.run();
    } finally {
      logger.detachAppender(appender);
      logger.setAdditive(additive);
    }
    return appender;
  }

  // ──────────────────────────────────────────────
  // 1. initiateTransfer
  // ──────────────────────────────────────────────

  @Test
  void initiateTransfer_happyPath_createsPendingTransactionAndPublishesEvents() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    stubAccountContexts();
    stubFraudAssessment(allowAssessment(0.12));
    stubSaveAssignsId();

    TransferResponse result = transactionService.initiateTransfer(request);

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    assertThat(captor.getValue().getTransactionStatus()).isEqualTo(TransactionStatus.PENDING);
    assertThat(captor.getValue().getSenderID()).isEqualTo(senderId);
    assertThat(captor.getValue().getRecipientID()).isEqualTo(recipientId);
    assertThat(captor.getValue().getFraudScore()).isEqualTo(0.12);
    assertThat(captor.getValue().getFraudModelVersion()).isEqualTo("model-v1");
    assertThat(captor.getValue().getFraudReasons()).isEqualTo("[]");
    assertThat(captor.getValue().getFraudCheckedAt()).isNotNull();

    verify(eventProducer).publishTransferStarted(transferId, senderId, recipientId, amount);
    verify(eventProducer).publishDebitRequest(senderId, transferId, amount);
    verify(eventProducer, never()).publishTransferBlocked(any(), any(), any(), any(), any(), anyDouble());
    verify(accountClient, never()).flagAccount(any(), any());
    assertThat(result.status()).isEqualTo(TransactionStatus.PENDING);
  }

  @Test
  void initiateTransfer_selfTransfer_throwsAndTouchesNothing() {
    var request = new CreateTransferRequest(senderId, senderId, amount, null);

    assertThatThrownBy(() -> transactionService.initiateTransfer(request))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must be different");

    verifyNoInteractions(transactionRepository, eventProducer, accountClient, fraudClient, fraudFeatureBuilder);
  }

  @Test
  void initiateTransfer_existingIdempotencyKey_returnsExistingWithoutSideEffects() {
    var existing = pendingTransaction();
    var request = new CreateTransferRequest(senderId, recipientId, amount, "key-123");
    when(transactionRepository.findByIdempotencyKey("key-123")).thenReturn(Optional.of(existing));

    TransferResponse result = transactionService.initiateTransfer(request);

    assertThat(result.id()).isEqualTo(existing.getId());
    verify(transactionRepository, never()).save(any());
    verifyNoInteractions(eventProducer, accountClient, fraudClient, fraudFeatureBuilder);
  }

  @Test
  void initiateTransfer_existingBlockedIdempotencyKey_returnsBlockedRecordWithoutReflagging() {
    var existing = blockedTransaction();
    var request = new CreateTransferRequest(senderId, recipientId, amount, "blocked-key");
    when(transactionRepository.findByIdempotencyKey("blocked-key")).thenReturn(Optional.of(existing));

    TransferResponse result = transactionService.initiateTransfer(request);

    assertThat(result.id()).isEqualTo(transferId);
    assertThat(result.status()).isEqualTo(TransactionStatus.FRAUD_BLOCKED);
    verify(transactionRepository, never()).save(any());
    verifyNoInteractions(eventProducer, accountClient, fraudClient, fraudFeatureBuilder);
  }

  @Test
  void initiateTransfer_newIdempotencyKey_proceedsAndPersistsKey() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, "key-456");
    when(transactionRepository.findByIdempotencyKey("key-456")).thenReturn(Optional.empty());
    stubAccountContexts();
    stubFraudAssessment(allowAssessment(0.12));
    when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

    transactionService.initiateTransfer(request);

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    assertThat(captor.getValue().getIdempotencyKey()).isEqualTo("key-456");
  }

  @Test
  void initiateTransfer_nullIdempotencyKey_skipsLookup() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    stubAccountContexts();
    stubFraudAssessment(allowAssessment(0.12));
    when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

    transactionService.initiateTransfer(request);

    verify(transactionRepository, never()).findByIdempotencyKey(any());
  }

  @Test
  void initiateTransfer_selfTransferTakesPriorityOverIdempotency() {
    var request = new CreateTransferRequest(senderId, senderId, amount, "key-789");

    assertThatThrownBy(() -> transactionService.initiateTransfer(request))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must be different");

    verify(transactionRepository, never()).findByIdempotencyKey(any());
    verifyNoInteractions(eventProducer, accountClient, fraudClient, fraudFeatureBuilder);
  }

  @Test
  void initiateTransfer_currentlyAllowsNonPositiveAmount_documentingGap() {
    var request = new CreateTransferRequest(senderId, recipientId, new BigDecimal("-10.00"), null);
    stubAccountContexts();
    stubFraudAssessment(allowAssessment(0.12));
    when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

    TransferResponse result = transactionService.initiateTransfer(request);

    assertThat(result.amount()).isEqualByComparingTo("-10.00");
  }

  @Test
  void initiateTransfer_blocked_savesFraudBlockedFlagsAccountAndPublishesBlockedEvent() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    stubAccountContexts();
    stubFraudAssessment(blockAssessment());
    stubSaveAssignsId();

    TransferResponse result = transactionService.initiateTransfer(request);

    assertThat(result.status()).isEqualTo(TransactionStatus.FRAUD_BLOCKED);

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    var saved = captor.getValue();
    assertThat(saved.getTransactionStatus()).isEqualTo(TransactionStatus.FRAUD_BLOCKED);
    assertThat(saved.getFraudScore()).isEqualTo(0.93);
    assertThat(saved.getFraudModelVersion()).isEqualTo("model-v1");
    assertThat(saved.getFraudCheckedAt()).isNotNull();
    assertThat(saved.getFraudReasons())
        .contains("\"code\":\"VELOCITY\"", "\"message\":\"Too many transfers\"")
        .contains("\"code\":\"BALANCE_DRAIN\"", "\"message\":\"Drains balance\"");

    String joinedReason = "Too many transfers; Drains balance";
    verify(accountClient).flagAccount(senderId, new FlagAccountRequest(transferId, joinedReason, 0.93));
    verify(eventProducer).publishTransferBlocked(
        transferId, senderId, recipientId, amount, joinedReason, 0.93);
    verify(eventProducer, never()).publishTransferStarted(any(), any(), any(), any());
    verify(eventProducer, never()).publishDebitRequest(any(), any(), any());
  }

  @Test
  void initiateTransfer_blocked_flaggingAccountFails_throws503AndPublishesNothing() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    stubAccountContexts();
    stubFraudAssessment(blockAssessment());
    stubSaveAssignsId();
    doThrow(new RestClientException("flag failed"))
        .when(accountClient).flagAccount(any(), any());

    assertThatThrownBy(() -> transactionService.initiateTransfer(request))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
          assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
          assertThat(e.getReason()).contains("flag");
        });

    verify(eventProducer, never()).publishTransferBlocked(any(), any(), any(), any(), any(), anyDouble());
    verify(eventProducer, never()).publishTransferStarted(any(), any(), any(), any());
    verify(eventProducer, never()).publishDebitRequest(any(), any(), any());
  }

  @Test
  void initiateTransfer_trustsFraudDecisionOverScore() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    stubAccountContexts();
    stubFraudAssessment(allowAssessment(0.99));
    stubSaveAssignsId();

    TransferResponse result = transactionService.initiateTransfer(request);

    assertThat(result.status()).isEqualTo(TransactionStatus.PENDING);
    verify(eventProducer).publishDebitRequest(senderId, transferId, amount);
    verify(accountClient, never()).flagAccount(any(), any());
  }

  @Test
  void initiateTransfer_senderUnderReview_throws409BeforeScoring() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    when(accountClient.getRiskContext(senderId)).thenReturn(
        new RiskContextResponse(senderId, "UNDER_REVIEW", new BigDecimal("100.00"), ACCOUNT_CREATED_AT));

    assertThatThrownBy(() -> transactionService.initiateTransfer(request))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
          assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
          assertThat(e.getReason()).contains("under review");
        });

    verify(transactionRepository, never()).save(any());
    verifyNoInteractions(fraudFeatureBuilder, fraudClient, eventProducer);
  }

  @Test
  void initiateTransfer_senderFrozen_throws409() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    when(accountClient.getRiskContext(senderId)).thenReturn(
        new RiskContextResponse(senderId, "FROZEN", new BigDecimal("100.00"), ACCOUNT_CREATED_AT));

    assertThatThrownBy(() -> transactionService.initiateTransfer(request))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
          assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
          assertThat(e.getReason()).contains("not active");
        });

    verify(transactionRepository, never()).save(any());
    verifyNoInteractions(fraudFeatureBuilder, fraudClient, eventProducer);
  }

  @Test
  void initiateTransfer_accountServiceDown_throws503() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    when(accountClient.getRiskContext(senderId)).thenThrow(new RestClientException("connection refused"));

    assertThatThrownBy(() -> transactionService.initiateTransfer(request))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
          assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
          assertThat(e.getReason()).contains("Account service");
        });

    verify(transactionRepository, never()).save(any());
    verifyNoInteractions(fraudFeatureBuilder, fraudClient, eventProducer);
  }

  @Test
  void initiateTransfer_nullSenderContext_throws503() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    when(accountClient.getRiskContext(senderId)).thenReturn(null);

    assertThatThrownBy(() -> transactionService.initiateTransfer(request))
        .isInstanceOfSatisfying(ResponseStatusException.class, e ->
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

    verify(transactionRepository, never()).save(any());
    verifyNoInteractions(fraudFeatureBuilder, fraudClient, eventProducer);
  }

  @Test
  void initiateTransfer_nullRecipientContext_throws503() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    when(accountClient.getRiskContext(senderId)).thenReturn(activeContext(senderId, "1000.00"));
    when(accountClient.getRiskContext(recipientId)).thenReturn(null);

    assertThatThrownBy(() -> transactionService.initiateTransfer(request))
        .isInstanceOfSatisfying(ResponseStatusException.class, e ->
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

    verify(transactionRepository, never()).save(any());
    verifyNoInteractions(fraudFeatureBuilder, fraudClient, eventProducer);
  }

  @Test
  void initiateTransfer_fraudServiceDownBelowCap_allowsWithFallbackModelVersionAndWarns() {
    var fallbackAmount = new BigDecimal("9999.99");
    var request = new CreateTransferRequest(senderId, recipientId, fallbackAmount, null);
    stubAccountContexts();
    stubFraudServiceUnavailable();
    stubSaveAssignsId();

    var appender = captureTransactionServiceLogs(() -> transactionService.initiateTransfer(request));

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    var saved = captor.getValue();
    assertThat(saved.getTransactionStatus()).isEqualTo(TransactionStatus.PENDING);
    assertThat(saved.getFraudScore()).isNull();
    assertThat(saved.getFraudModelVersion()).isEqualTo("fraud-service-unavailable");
    assertThat(saved.getFraudReasons()).isEqualTo("[]");
    assertThat(saved.getFraudCheckedAt()).isNotNull();

    verify(eventProducer).publishTransferStarted(transferId, senderId, recipientId, fallbackAmount);
    verify(eventProducer).publishDebitRequest(senderId, transferId, fallbackAmount);
    verify(eventProducer, never()).publishTransferBlocked(any(), any(), any(), any(), any(), anyDouble());
    verify(accountClient, never()).flagAccount(any(), any());

    assertThat(appender.list)
        .anyMatch(event -> event.getLevel() == Level.WARN
            && event.getFormattedMessage().contains("absolute cap"));
  }

  @Test
  void initiateTransfer_fraudServiceDownAtCap_blocksWithLocalReason() {
    var capAmount = new BigDecimal("10000");
    var request = new CreateTransferRequest(senderId, recipientId, capAmount, null);
    stubAccountContexts();
    stubFraudServiceUnavailable();
    stubSaveAssignsId();

    var result = captureTransactionServiceLogs(
        () -> transactionService.initiateTransfer(request));

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    var saved = captor.getValue();
    assertThat(saved.getTransactionStatus()).isEqualTo(TransactionStatus.FRAUD_BLOCKED);
    assertThat(saved.getFraudScore()).isEqualTo(1.0);
    assertThat(saved.getFraudModelVersion()).isEqualTo("fraud-service-unavailable");
    assertThat(saved.getFraudReasons())
        .contains("\"code\":\"ABSOLUTE_CAP\"", "absolute cap");
    assertThat(saved.getFraudCheckedAt()).isNotNull();

    ArgumentCaptor<FlagAccountRequest> flagCaptor = ArgumentCaptor.forClass(FlagAccountRequest.class);
    verify(accountClient).flagAccount(eq(senderId), flagCaptor.capture());
    assertThat(flagCaptor.getValue().transferId()).isEqualTo(transferId);
    assertThat(flagCaptor.getValue().score()).isEqualTo(1.0);
    assertThat(flagCaptor.getValue().reason()).contains("absolute cap");

    verify(eventProducer).publishTransferBlocked(
        transferId, senderId, recipientId, capAmount, flagCaptor.getValue().reason(), 1.0);
    verify(eventProducer, never()).publishTransferStarted(any(), any(), any(), any());
    verify(eventProducer, never()).publishDebitRequest(any(), any(), any());

    assertThat(result.list)
        .anyMatch(event -> event.getLevel() == Level.WARN);
  }

  // ──────────────────────────────────────────────
  // 2. onDebitCompleted
  // ──────────────────────────────────────────────

  @Test
  void onDebitCompleted_alreadyProcessed_isNoOp() {
    var event = new DebitCompletedEvent(senderId, transferId, new BigDecimal("50.00"));
    when(processedEventRepository.existsById(transferId + ":debit-completed")).thenReturn(true);

    transactionService.onDebitCompleted(event);

    verify(transactionRepository, never()).findById(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onDebitCompleted_transactionNotFound_isNoOp() {
    var event = new DebitCompletedEvent(senderId, transferId, new BigDecimal("50.00"));
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.empty());

    transactionService.onDebitCompleted(event);

    verify(processedEventRepository, never()).save(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onDebitCompleted_transactionNotPending_isNoOp() {
    var transaction = pendingTransaction();
    transaction.setTransactionStatus(TransactionStatus.COMPLETED);
    var event = new DebitCompletedEvent(senderId, transferId, new BigDecimal("50.00"));
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    transactionService.onDebitCompleted(event);

    verify(processedEventRepository, never()).save(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onDebitCompleted_happyPath_creditsRecipientAndMarksProcessed() {
    var transaction = pendingTransaction();
    var event = new DebitCompletedEvent(senderId, transferId, new BigDecimal("50.00"));
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    transactionService.onDebitCompleted(event);

    verify(processedEventRepository)
        .save(argThat(pe -> pe.getKey().equals(transferId + ":debit-completed")));
    verify(eventProducer).publishCreditRequest(eq(recipientId), eq(transferId), eq(amount));
  }

  // ──────────────────────────────────────────────
  // 3. onDebitFailed
  // ──────────────────────────────────────────────

  @Test
  void onDebitFailed_alreadyProcessed_isNoOp() {
    var event = new DebitFailedEvent(senderId, transferId, "Insufficient funds");
    when(processedEventRepository.existsById(transferId + ":debit-failed")).thenReturn(true);

    transactionService.onDebitFailed(event);

    verify(transactionRepository, never()).findById(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onDebitFailed_transactionNotFound_isNoOp() {
    var event = new DebitFailedEvent(senderId, transferId, "Insufficient funds");
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.empty());

    transactionService.onDebitFailed(event);

    verify(processedEventRepository, never()).save(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onDebitFailed_transactionNotPending_isNoOp() {
    var transaction = pendingTransaction();
    transaction.setTransactionStatus(TransactionStatus.COMPLETED);
    var event = new DebitFailedEvent(senderId, transferId, "Insufficient funds");
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    transactionService.onDebitFailed(event);

    verify(processedEventRepository, never()).save(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onDebitFailed_happyPath_marksFailedAndPublishesTransferFailed() {
    var transaction = pendingTransaction();
    var event = new DebitFailedEvent(senderId, transferId, "Insufficient funds");
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    transactionService.onDebitFailed(event);

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    assertThat(captor.getValue().getTransactionStatus()).isEqualTo(TransactionStatus.FAILED);

    verify(eventProducer).publishTransferFailed(transferId, senderId, recipientId, amount, "Insufficient funds");
  }

  // ──────────────────────────────────────────────
  // 4. onCreditCompleted
  // ──────────────────────────────────────────────

  @Test
  void onCreditCompleted_alreadyProcessed_isNoOp() {
    var event = new CreditCompletedEvent(recipientId, transferId, new BigDecimal("150.00"));
    when(processedEventRepository.existsById(transferId + ":credit-completed")).thenReturn(true);

    transactionService.onCreditCompleted(event);

    verify(transactionRepository, never()).findById(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onCreditCompleted_transactionNotFound_isNoOp() {
    var event = new CreditCompletedEvent(recipientId, transferId, new BigDecimal("150.00"));
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.empty());

    transactionService.onCreditCompleted(event);

    verify(processedEventRepository, never()).save(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onCreditCompleted_transactionNotPending_isNoOp() {
    var transaction = pendingTransaction();
    transaction.setTransactionStatus(TransactionStatus.FAILED);
    var event = new CreditCompletedEvent(recipientId, transferId, new BigDecimal("150.00"));
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    transactionService.onCreditCompleted(event);

    verify(processedEventRepository, never()).save(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onCreditCompleted_happyPath_marksCompletedAndPublishes() {
    var transaction = pendingTransaction();
    var event = new CreditCompletedEvent(recipientId, transferId, new BigDecimal("150.00"));
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    transactionService.onCreditCompleted(event);

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    assertThat(captor.getValue().getTransactionStatus()).isEqualTo(TransactionStatus.COMPLETED);

    verify(eventProducer).publishTransferCompleted(transferId, senderId, recipientId, amount);
  }

  // ──────────────────────────────────────────────
  // 5. onCreditFailed
  // ──────────────────────────────────────────────

  @Test
  void onCreditFailed_alreadyProcessed_isNoOp() {
    var event = new CreditFailedEvent(recipientId, transferId, "Account is closed");
    when(processedEventRepository.existsById(transferId + ":credit-failed")).thenReturn(true);

    transactionService.onCreditFailed(event);

    verify(transactionRepository, never()).findById(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onCreditFailed_transactionNotFound_isNoOp() {
    var event = new CreditFailedEvent(recipientId, transferId, "Account is closed");
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.empty());

    transactionService.onCreditFailed(event);

    verify(processedEventRepository, never()).save(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onCreditFailed_transactionNotPending_isNoOp() {
    var transaction = pendingTransaction();
    transaction.setTransactionStatus(TransactionStatus.COMPLETED);
    var event = new CreditFailedEvent(recipientId, transferId, "Account is closed");
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    transactionService.onCreditFailed(event);

    verify(processedEventRepository, never()).save(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void onCreditFailed_happyPath_reversesDebitAndMarksFailed() {
    var transaction = pendingTransaction();
    var event = new CreditFailedEvent(recipientId, transferId, "Account is closed");
    when(processedEventRepository.existsById(anyString())).thenReturn(false);
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    transactionService.onCreditFailed(event);

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    assertThat(captor.getValue().getTransactionStatus()).isEqualTo(TransactionStatus.FAILED);

    verify(eventProducer).publishDebitReversalRequested(senderId, transferId, amount);
    verify(eventProducer).publishTransferFailed(transferId, senderId, recipientId, amount, "Account is closed");
  }

  // ──────────────────────────────────────────────
  // 6. getTransferById
  // ──────────────────────────────────────────────

  @Test
  void getTransferById_found_returnsResponse() {
    var transaction = pendingTransaction();
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    TransferResponse result = transactionService.getTransferById(transferId);

    assertThat(result.id()).isEqualTo(transferId);
  }

  @Test
  void getTransferById_notFound_throws() {
    when(transactionRepository.findById(transferId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> transactionService.getTransferById(transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Transfer not found");
  }

  // ──────────────────────────────────────────────
  // 7. getTransfersByAccount
  // ──────────────────────────────────────────────

  @Test
  void getTransfersByAccount_returnsMappedPage() {
    var pageable = PageRequest.of(0, 10);
    var transaction = pendingTransaction();
    var page = new PageImpl<>(List.of(transaction));
    when(transactionRepository.findBySenderIDOrRecipientIDOrderByCreatedAtDesc(senderId, senderId, pageable))
        .thenReturn(page);

    Page<TransferResponse> result = transactionService.getTransfersByAccount(senderId, pageable);

    assertThat(result.getContent()).hasSize(1);
    assertThat(result.getContent().get(0).id()).isEqualTo(transferId);
  }

  @Test
  void getTransfersByAccount_noResults_returnsEmptyPage() {
    var pageable = PageRequest.of(0, 10);
    when(transactionRepository.findBySenderIDOrRecipientIDOrderByCreatedAtDesc(senderId, senderId, pageable))
        .thenReturn(Page.empty());

    Page<TransferResponse> result = transactionService.getTransfersByAccount(senderId, pageable);

    assertThat(result.getContent()).isEmpty();
  }

  // ──────────────────────────────────────────────
  // 8. admin transfer queries
  // ──────────────────────────────────────────────

  @Test
  void searchTransfers_delegatesFiltersAndMapsResponses() {
    var pageable = PageRequest.of(0, 20);
    var transaction = blockedTransaction();
    when(transactionRepository.search(senderId, TransactionStatus.FRAUD_BLOCKED, pageable))
        .thenReturn(new PageImpl<>(List.of(transaction), pageable, 1));

    Page<AdminTransferResponse> result = transactionService
        .searchTransfers(senderId, TransactionStatus.FRAUD_BLOCKED, pageable);

    assertThat(result.getTotalElements()).isEqualTo(1);
    var response = result.getContent().get(0);
    assertThat(response.id()).isEqualTo(transferId);
    assertThat(response.amount()).isEqualByComparingTo(amount);
    assertThat(response.status()).isEqualTo(TransactionStatus.FRAUD_BLOCKED);
    assertThat(response.senderAccountId()).isEqualTo(senderId);
    assertThat(response.recipientAccountId()).isEqualTo(recipientId);
    assertThat(response.fraudScore()).isEqualTo(0.93);
    assertThat(response.fraudReasons()).containsExactly("Too many transfers");
    assertThat(response.fraudModelVersion()).isEqualTo("model-v1");
    assertThat(response.fraudCheckedAt()).isNotNull();
  }

  @Test
  void searchTransfers_noFilters_mapsAllResults() {
    var pageable = PageRequest.of(0, 20);
    when(transactionRepository.search(null, null, pageable))
        .thenReturn(new PageImpl<>(List.of(pendingTransaction()), pageable, 1));

    Page<AdminTransferResponse> result = transactionService.searchTransfers(null, null, pageable);

    assertThat(result.getContent()).hasSize(1);
  }

  @Test
  void getAdminTransferById_found_returnsResponseWithParsedReasons() {
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(blockedTransaction()));

    AdminTransferResponse result = transactionService.getAdminTransferById(transferId);

    assertThat(result.id()).isEqualTo(transferId);
    assertThat(result.status()).isEqualTo(TransactionStatus.FRAUD_BLOCKED);
    assertThat(result.fraudReasons()).containsExactly("Too many transfers");
  }

  @Test
  void getAdminTransferById_malformedReasons_returnsRawStringAsSingleMessage() {
    var transaction = blockedTransaction();
    transaction.setFraudReasons("not-json");
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    AdminTransferResponse result = transactionService.getAdminTransferById(transferId);

    assertThat(result.fraudReasons()).containsExactly("not-json");
  }

  @Test
  void getAdminTransferById_noReasons_returnsEmptyList() {
    var transaction = pendingTransaction();
    when(transactionRepository.findById(transferId)).thenReturn(Optional.of(transaction));

    AdminTransferResponse result = transactionService.getAdminTransferById(transferId);

    assertThat(result.fraudReasons()).isEmpty();
  }

  @Test
  void getAdminTransferById_notFound_throws() {
    when(transactionRepository.findById(transferId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> transactionService.getAdminTransferById(transferId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Transfer not found");
  }
}
