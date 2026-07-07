package com.bank.app.account.kafka;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.bank.app.account.event.CashDepositedEvent;
import com.bank.app.account.event.CashWithdrawnEvent;
import com.bank.app.account.event.CreditCompletedEvent;
import com.bank.app.account.event.CreditFailedEvent;
import com.bank.app.account.event.DebitCompletedEvent;
import com.bank.app.account.event.DebitFailedEvent;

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

  public void publishReversalCompleted(UUID accountId, UUID transferId, BigDecimal balance) {
    CreditCompletedEvent event = new CreditCompletedEvent(accountId, transferId, balance);
    kafkaTemplate.send("reversal-completed", event);
  }

  public void publishReversalFailed(UUID accountId, UUID transferId, String reason) {
    CreditFailedEvent event = new CreditFailedEvent(accountId, transferId, reason);
    kafkaTemplate.send("reversal-failed", event);

  }

  public void publishCashDeposited(UUID accountId, UUID operationId, BigDecimal amount) {
    var event = new CashDepositedEvent(accountId, operationId, amount, Instant.now());
    kafkaTemplate.send("cash-deposited", event);
  }

  public void publishCashWithdrawn(UUID accountId, UUID operationId, BigDecimal amount) {
    var event = new CashWithdrawnEvent(accountId, operationId, amount, Instant.now());
    kafkaTemplate.send("cash-withdrawn", event);
  }

}
