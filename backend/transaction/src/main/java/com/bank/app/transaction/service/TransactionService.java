package com.bank.app.transaction.service;

import org.springframework.stereotype.Service;

import com.bank.app.transaction.repository.TransactionRepository;

import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class TransactionService {

  private TransactionRepository transactionRepository;

}
