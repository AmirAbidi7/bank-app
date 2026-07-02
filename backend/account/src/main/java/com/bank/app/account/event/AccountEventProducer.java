package com.bank.app.account.event;

import java.util.UUID;

import org.springframework.stereotype.Component;

import lombok.AllArgsConstructor;

@Component
@AllArgsConstructor
public class AccountEventProducer {

  // TODO: Inject KafkaTemplate<String, String> once Kafka event types are defined

  public void publishDebitCompleted(UUID accountId, UUID transferId, java.math.BigDecimal newBalance) {
    // TODO: create DebitCompletedEvent record, serialize to JSON, send to "debit-completed" topic
  }

  public void publishDebitFailed(UUID accountId, UUID transferId, String reason) {
    // TODO: create DebitFailedEvent record, serialize to JSON, send to "debit-failed" topic
  }

  public void publishCreditCompleted(UUID accountId, UUID transferId, java.math.BigDecimal newBalance) {
    // TODO: create CreditCompletedEvent record, serialize to JSON, send to "credit-completed" topic
  }
}
