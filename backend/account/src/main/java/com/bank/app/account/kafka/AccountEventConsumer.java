package com.bank.app.account.kafka;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.bank.app.account.event.CreditRequest;
import com.bank.app.account.event.DebitRequest;
import com.bank.app.account.service.AccountService;

import lombok.AllArgsConstructor;

@Component
@AllArgsConstructor
public class AccountEventConsumer {

  private final AccountService accountService;

  @KafkaListener(topics = "debit-requested")
  public void debitRequestedEvent(DebitRequest debitRequest) {
    accountService.debit(debitRequest.accountId(), debitRequest.amount(), debitRequest.transferId());
  }

  @KafkaListener(topics = "credit-requested")
  public void creditRequestedEvent(CreditRequest creditRequest) {
    accountService.credit(creditRequest.accountId(), creditRequest.amount(), creditRequest.transferId());
  }
}
