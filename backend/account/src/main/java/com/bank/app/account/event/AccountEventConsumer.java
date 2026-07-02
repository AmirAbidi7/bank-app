package com.bank.app.account.event;

import org.springframework.stereotype.Component;

import com.bank.app.account.service.AccountService;

import lombok.AllArgsConstructor;

@Component
@AllArgsConstructor
public class AccountEventConsumer {

  private final AccountService accountService;

  // TODO: add @KafkaListener(topics = "debit-requested") — parse JSON into DebitRequestedEvent,
  //       then call accountService.debit(request.accountId(), request.amount(), request.transferId())

  // TODO: add @KafkaListener(topics = "credit-requested") — parse JSON into CreditRequestedEvent,
  //       then call accountService.credit(request.accountId(), request.amount(), request.transferId())
}
