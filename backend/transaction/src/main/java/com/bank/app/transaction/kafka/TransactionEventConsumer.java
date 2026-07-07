package com.bank.app.transaction.kafka;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.bank.app.transaction.event.CreditCompletedEvent;
import com.bank.app.transaction.event.CreditFailedEvent;
import com.bank.app.transaction.event.DebitCompletedEvent;
import com.bank.app.transaction.event.DebitFailedEvent;
import com.bank.app.transaction.service.TransactionService;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@AllArgsConstructor
@Slf4j
public class TransactionEventConsumer {

  private final TransactionService transactionService;

  @KafkaListener(topics = "debit-completed")
  public void onDebitCompleted(DebitCompletedEvent event) {
    log.info("Debit completed for transfer {}: account {}, new balance {}",
        event.transferId(), event.accountId(), event.newBalance());
    transactionService.onDebitCompleted(event);
  }

  @KafkaListener(topics = "debit-failed")
  public void onDebitFailed(DebitFailedEvent event) {
    log.warn("Debit failed for transfer {}: account {}, reason {}",
        event.transferId(), event.accountId(), event.reason());
    transactionService.onDebitFailed(event);
  }

  @KafkaListener(topics = "credit-completed")
  public void onCreditCompleted(CreditCompletedEvent event) {
    log.info("Credit completed for transfer {}: account {}, new balance {}",
        event.transferId(), event.accountId(), event.newBalance());
    transactionService.onCreditCompleted(event);
  }

  @KafkaListener(topics = "credit-failed")
  public void onCreditFailed(CreditFailedEvent event) {
    log.warn("Credit failed for transfer {}: account {}, reason {}",
        event.transferId(), event.accountId(), event.reason());
    transactionService.onCreditFailed(event);
  }
}
