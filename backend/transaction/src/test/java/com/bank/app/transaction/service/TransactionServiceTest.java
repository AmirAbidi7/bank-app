package com.bank.app.transaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.bank.app.transaction.dto.CreateTransferRequest;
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

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

  @Mock
  private TransactionRepository transactionRepository;

  @Mock
  private ProcessedEventRepository processedEventRepository;

  @Mock
  private TransactionEventProducer eventProducer;

  @InjectMocks
  private TransactionService transactionService;

  private UUID senderId;
  private UUID recipientId;
  private UUID transferId;
  private BigDecimal amount;

  @BeforeEach
  void setUp() {
    senderId = UUID.randomUUID();
    recipientId = UUID.randomUUID();
    transferId = UUID.randomUUID();
    amount = new BigDecimal("50.00");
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

  // ──────────────────────────────────────────────
  // 1. initiateTransfer
  // ──────────────────────────────────────────────

  @Test
  void initiateTransfer_happyPath_createsPendingTransactionAndPublishesEvents() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
    when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
      Transaction t = inv.getArgument(0);
      t.setId(transferId);
      return t;
    });

    TransferResponse result = transactionService.initiateTransfer(request);

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    assertThat(captor.getValue().getTransactionStatus()).isEqualTo(TransactionStatus.PENDING);
    assertThat(captor.getValue().getSenderID()).isEqualTo(senderId);
    assertThat(captor.getValue().getRecipientID()).isEqualTo(recipientId);

    verify(eventProducer).publishTransferStarted(transferId, senderId, recipientId, amount);
    verify(eventProducer).publishDebitRequest(senderId, transferId, amount);
    assertThat(result.status()).isEqualTo(TransactionStatus.PENDING);
  }

  @Test
  void initiateTransfer_selfTransfer_throwsAndTouchesNothing() {
    var request = new CreateTransferRequest(senderId, senderId, amount, null);

    assertThatThrownBy(() -> transactionService.initiateTransfer(request))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must be different");

    verifyNoInteractions(transactionRepository, eventProducer);
  }

  @Test
  void initiateTransfer_existingIdempotencyKey_returnsExistingWithoutSideEffects() {
    var existing = pendingTransaction();
    var request = new CreateTransferRequest(senderId, recipientId, amount, "key-123");
    when(transactionRepository.findByIdempotencyKey("key-123")).thenReturn(Optional.of(existing));

    TransferResponse result = transactionService.initiateTransfer(request);

    assertThat(result.id()).isEqualTo(existing.getId());
    verify(transactionRepository, never()).save(any());
    verifyNoInteractions(eventProducer);
  }

  @Test
  void initiateTransfer_newIdempotencyKey_proceedsAndPersistsKey() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, "key-456");
    when(transactionRepository.findByIdempotencyKey("key-456")).thenReturn(Optional.empty());
    when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

    transactionService.initiateTransfer(request);

    ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
    verify(transactionRepository).save(captor.capture());
    assertThat(captor.getValue().getIdempotencyKey()).isEqualTo("key-456");
  }

  @Test
  void initiateTransfer_nullIdempotencyKey_skipsLookup() {
    var request = new CreateTransferRequest(senderId, recipientId, amount, null);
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
    verifyNoInteractions(eventProducer);
  }

  @Test
  void initiateTransfer_currentlyAllowsNonPositiveAmount_documentingGap() {
    var request = new CreateTransferRequest(senderId, recipientId, new BigDecimal("-10.00"), null);
    when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

    TransferResponse result = transactionService.initiateTransfer(request);

    assertThat(result.amount()).isEqualByComparingTo("-10.00");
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
}
