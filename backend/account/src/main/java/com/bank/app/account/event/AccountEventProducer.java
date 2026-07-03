package com.bank.app.account.event;

import java.util.UUID;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.bank.app.account.dto.CreditCompletedEvent;
import com.bank.app.account.dto.CreditFailedEvent;
import com.bank.app.account.dto.DebitCompletedEvent;
import com.bank.app.account.dto.DebitFailedEvent;

import lombok.AllArgsConstructor;

@Component
@AllArgsConstructor
public class AccountEventProducer {

  private final KafkaTemplate<String, Object> kafkaTemplate;

  public void publishDebitCompleted(UUID accountId, UUID transferId, java.math.BigDecimal newBalance) {
    DebitCompletedEvent event = new DebitCompletedEvent(accountId, transferId, newBalance);
    kafkaTemplate.send("debit-completed", event);
  }

  public void publishDebitFailed(UUID accountId, UUID transferId, String reason) {
    DebitFailedEvent event = new DebitFailedEvent(accountId, transferId, reason);
    kafkaTemplate.send("debit-failed", event);
  }

  public void publishCreditCompleted(UUID accountId, UUID transferId, java.math.BigDecimal newBalance) {
    CreditCompletedEvent event = new CreditCompletedEvent(accountId, transferId, newBalance);
    kafkaTemplate.send("credit-completed", event);
  }

  public void publishCreditFailed(UUID accountId, UUID transferId, String reason) {
    CreditFailedEvent event = new CreditFailedEvent(accountId, transferId, reason);
    kafkaTemplate.send("credit-failed", event);

  }
}
