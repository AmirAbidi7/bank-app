package com.bank.app.transaction.kafka;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.bank.app.transaction.event.CreditRequest;
import com.bank.app.transaction.event.DebitRequest;
import com.bank.app.transaction.event.TransferCompletedEvent;
import com.bank.app.transaction.event.TransferFailedEvent;
import com.bank.app.transaction.event.TransferStartedEvent;

import lombok.AllArgsConstructor;

@Component
@AllArgsConstructor
public class TransactionEventProducer {

  private final KafkaTemplate<String, Object> kafkaTemplate;

  public void publishDebitRequest(UUID accountId, UUID transferId, BigDecimal amount) {
    kafkaTemplate.send("debit-requested", new DebitRequest(accountId, transferId, amount));
  }

  public void publishCreditRequest(UUID accountId, UUID transferId, BigDecimal amount) {
    kafkaTemplate.send("credit-requested", new CreditRequest(accountId, transferId, amount));
  }

  public void publishTransferStarted(UUID transferId, UUID senderId, UUID recipientId, BigDecimal amount) {
    kafkaTemplate.send("transfer-started", new TransferStartedEvent(transferId, senderId, recipientId, amount));
  }

  public void publishTransferCompleted(UUID transferId, UUID senderId, UUID recipientId, BigDecimal amount) {
    kafkaTemplate.send("transfer-completed", new TransferCompletedEvent(transferId, senderId, recipientId, amount));
  }

  public void publishTransferFailed(UUID transferId, UUID senderId, UUID recipientId, BigDecimal amount, String reason) {
    kafkaTemplate.send("transfer-failed", new TransferFailedEvent(transferId, senderId, recipientId, amount, reason));
  }
}
