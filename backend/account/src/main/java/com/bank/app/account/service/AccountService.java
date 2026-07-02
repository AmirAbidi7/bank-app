package com.bank.app.account.service;

import org.springframework.stereotype.Service;

import com.bank.app.account.repository.AccountRepository;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@Service
@NoArgsConstructor
@AllArgsConstructor
public class AccountService {
  private AccountRepository accountRepository;

}
