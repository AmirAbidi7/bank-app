package com.bank.app.account.kafka;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bank.app.account.event.CreditRequest;
import com.bank.app.account.event.DebitRequest;
import com.bank.app.account.service.AccountService;

import lombok.AllArgsConstructor;

@Component
@AllArgsConstructor
public class AccountEventConsumer {

  private static final Logger log = LoggerFactory.getLogger(AccountEventConsumer.class);

  private final AccountService accountService;
  private final AccountEventProducer eventProducer;

  @KafkaListener(topics = "debit-requested")
  public void debitRequestedEvent(DebitRequest debitRequest) {
    try {
      accountService.debit(debitRequest.accountId(), debitRequest.amount(), debitRequest.transferId());
    } catch (IllegalArgumentException e) {
      log.warn("Debit validation failed for transfer {}: {}", debitRequest.transferId(), e.getMessage());
      eventProducer.publishDebitFailed(debitRequest.accountId(), debitRequest.transferId(), e.getMessage());
    } catch (IllegalStateException e) {
      log.warn("Debit rejected for transfer {}: {}", debitRequest.transferId(), e.getMessage());
    } catch (Exception e) {
      log.error("Unexpected error processing debit request {}: {}", debitRequest.transferId(), e.getMessage(), e);
      eventProducer.publishDebitFailed(debitRequest.accountId(), debitRequest.transferId(),
          "Unexpected error: " + e.getMessage());
    }
  }

  @KafkaListener(topics = "credit-requested")
  public void creditRequestedEvent(CreditRequest creditRequest) {
    try {
      accountService.credit(creditRequest.accountId(), creditRequest.amount(), creditRequest.transferId());
    } catch (IllegalArgumentException e) {
      log.warn("Credit validation failed for transfer {}: {}", creditRequest.transferId(), e.getMessage());
      eventProducer.publishCreditFailed(creditRequest.accountId(), creditRequest.transferId(), e.getMessage());
    } catch (IllegalStateException e) {
      log.warn("Credit rejected for transfer {}: {}", creditRequest.transferId(), e.getMessage());
    } catch (Exception e) {
      log.error("Unexpected error processing credit request {}: {}", creditRequest.transferId(), e.getMessage(), e);
      eventProducer.publishCreditFailed(creditRequest.accountId(), creditRequest.transferId(),
          "Unexpected error: " + e.getMessage());
    }
  }

  @KafkaListener(topics = "debit-reversal-requested")
  public void debitReversalRequested(CreditRequest creditRequest) {
    try {
      accountService.reverseDebit(creditRequest.accountId(), creditRequest.amount(), creditRequest.transferId());
    } catch (IllegalArgumentException e) {
      log.warn("Reversal validation failed for transfer {}: {}", creditRequest.transferId(), e.getMessage());
      eventProducer.publishReversalFailed(creditRequest.accountId(), creditRequest.transferId(), e.getMessage());
    } catch (IllegalStateException e) {
      log.warn("Reversal rejected for transfer {}: {}", creditRequest.transferId(), e.getMessage());
    } catch (Exception e) {
      log.error("Unexpected error processing reversal request {}: {}", creditRequest.transferId(), e.getMessage(), e);
      eventProducer.publishReversalFailed(creditRequest.accountId(), creditRequest.transferId(),
          "Unexpected error: " + e.getMessage());
    }

  }
}
