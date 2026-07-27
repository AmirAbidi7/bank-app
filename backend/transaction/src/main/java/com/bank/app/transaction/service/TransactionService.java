package com.bank.app.transaction.service;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class TransactionService {

  private final TransactionRepository transactionRepository;
  private final ProcessedEventRepository processedEventRepository;
  private final TransactionEventProducer eventProducer;

  @Transactional
  public TransferResponse initiateTransfer(CreateTransferRequest request) {
    if (request.senderAccountId().equals(request.recipientAccountId())) {
      throw new IllegalArgumentException("Sender and recipient accounts must be different");
    }

    if (request.idempotencyKey() != null) {
      var existing = transactionRepository.findByIdempotencyKey(request.idempotencyKey());
      if (existing.isPresent()) {
        return TransferResponse.from(existing.get());
      }
    }

    var transaction = new Transaction();
    transaction.setAmount(request.amount());
    transaction.setSenderID(request.senderAccountId());
    transaction.setRecipientID(request.recipientAccountId());
    transaction.setTransactionStatus(TransactionStatus.PENDING);
    transaction.setIdempotencyKey(request.idempotencyKey());

    var saved = transactionRepository.save(transaction);

    eventProducer.publishTransferStarted(saved.getId(), saved.getSenderID(), saved.getRecipientID(), saved.getAmount());
    eventProducer.publishDebitRequest(saved.getSenderID(), saved.getId(), saved.getAmount());

    return TransferResponse.from(saved);
  }

  @Transactional
  public void onDebitCompleted(DebitCompletedEvent event) {
    var processedKey = event.transferId() + ":debit-completed";
    if (processedEventRepository.existsById(processedKey)) {
      return;
    }

    var transaction = transactionRepository.findById(event.transferId()).orElse(null);
    if (transaction == null || transaction.getTransactionStatus() != TransactionStatus.PENDING) {
      return;
    }

    processedEventRepository.save(new ProcessedEvent(processedKey));
    eventProducer.publishCreditRequest(transaction.getRecipientID(), event.transferId(), transaction.getAmount());
  }

  @Transactional
  public void onDebitFailed(DebitFailedEvent event) {
    var processedKey = event.transferId() + ":debit-failed";
    if (processedEventRepository.existsById(processedKey)) {
      return;
    }

    var transaction = transactionRepository.findById(event.transferId()).orElse(null);
    if (transaction == null || transaction.getTransactionStatus() != TransactionStatus.PENDING) {
      return;
    }

    processedEventRepository.save(new ProcessedEvent(processedKey));
    transaction.setTransactionStatus(TransactionStatus.FAILED);
    transactionRepository.save(transaction);

    eventProducer.publishTransferFailed(
        transaction.getId(), transaction.getSenderID(), transaction.getRecipientID(),
        transaction.getAmount(), event.reason());
  }

  @Transactional
  public void onCreditCompleted(CreditCompletedEvent event) {
    var processedKey = event.transferId() + ":credit-completed";
    if (processedEventRepository.existsById(processedKey)) {
      return;
    }

    var transaction = transactionRepository.findById(event.transferId()).orElse(null);
    if (transaction == null || transaction.getTransactionStatus() != TransactionStatus.PENDING) {
      return;
    }

    processedEventRepository.save(new ProcessedEvent(processedKey));
    transaction.setTransactionStatus(TransactionStatus.COMPLETED);
    transactionRepository.save(transaction);

    eventProducer.publishTransferCompleted(
        transaction.getId(), transaction.getSenderID(), transaction.getRecipientID(), transaction.getAmount());
  }

  @Transactional
  public void onCreditFailed(CreditFailedEvent event) {
    var processedKey = event.transferId() + ":credit-failed";
    if (processedEventRepository.existsById(processedKey)) {
      return;
    }

    var transaction = transactionRepository.findById(event.transferId()).orElse(null);
    if (transaction == null || transaction.getTransactionStatus() != TransactionStatus.PENDING) {
      return;
    }

    processedEventRepository.save(new ProcessedEvent(processedKey));
    transaction.setTransactionStatus(TransactionStatus.FAILED);
    transactionRepository.save(transaction);

    eventProducer.publishDebitReversalRequested(transaction.getSenderID(), transaction.getId(),
        transaction.getAmount());

    eventProducer.publishTransferFailed(
        transaction.getId(), transaction.getSenderID(), transaction.getRecipientID(),
        transaction.getAmount(), event.reason());
  }

  @Transactional(readOnly = true)
  public TransferResponse getTransferById(UUID id) {
    var transaction = transactionRepository.findById(id)
        .orElseThrow(() -> new IllegalArgumentException("Transfer not found"));
    return TransferResponse.from(transaction);
  }

  @Transactional(readOnly = true)
  public Page<TransferResponse> getTransfersByAccount(UUID accountId, Pageable pageable) {
    return transactionRepository
        .findBySenderIDOrRecipientIDOrderByCreatedAtDesc(accountId, accountId, pageable)
        .map(TransferResponse::from);
  }
}
