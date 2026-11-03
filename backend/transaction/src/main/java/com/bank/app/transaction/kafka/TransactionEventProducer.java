package com.bank.app.transaction.kafka;

import java.math.BigDecimal;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.bank.app.transaction.event.CreditRequest;
import com.bank.app.transaction.event.DebitRequest;
import com.bank.app.transaction.event.TransferBlockedEvent;
import com.bank.app.transaction.event.TransferCompletedEvent;
import com.bank.app.transaction.event.TransferFailedEvent;
import com.bank.app.transaction.event.TransferStartedEvent;

@Component
public class TransactionEventProducer {

  private static final Logger log = LoggerFactory.getLogger(TransactionEventProducer.class);

  private final KafkaTemplate<String, Object> kafkaTemplate;

  public TransactionEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
    this.kafkaTemplate = kafkaTemplate;
  }

  private void send(String topic, Object event) {
    try {
      kafkaTemplate.send(topic, event).get(10, java.util.concurrent.TimeUnit.SECONDS);
    } catch (Exception e) {
      log.error("Failed to publish event to topic {}: {}", topic, e.getMessage(), e);
      throw new RuntimeException("Failed to publish event to " + topic, e);
    }
  }

  public void publishDebitRequest(UUID accountId, UUID transferId, BigDecimal amount) {
    send("debit-requested", new DebitRequest(accountId, transferId, amount));
  }

  public void publishCreditRequest(UUID accountId, UUID transferId, BigDecimal amount) {
    send("credit-requested", new CreditRequest(accountId, transferId, amount));
  }

  public void publishDebitReversalRequested(UUID accountId, UUID transferId, BigDecimal amount) {
    send("debit-reversal-requested", new CreditRequest(accountId, transferId, amount));
  }

  public void publishTransferStarted(UUID transferId, UUID senderId, UUID recipientId, BigDecimal amount) {
    send("transfer-started", new TransferStartedEvent(transferId, senderId, recipientId, amount));
  }

  public void publishTransferCompleted(UUID transferId, UUID senderId, UUID recipientId, BigDecimal amount) {
    send("transfer-completed", new TransferCompletedEvent(transferId, senderId, recipientId, amount));
  }

  public void publishTransferFailed(UUID transferId, UUID senderId, UUID recipientId, BigDecimal amount,
      String reason) {
    send("transfer-failed", new TransferFailedEvent(transferId, senderId, recipientId, amount, reason));
  }

  public void publishTransferBlocked(UUID transferId, UUID senderId, UUID recipientId, BigDecimal amount,
      String reason, double score) {
    send("transfer-blocked", new TransferBlockedEvent(transferId, senderId, recipientId, amount, reason, score));
  }
}
