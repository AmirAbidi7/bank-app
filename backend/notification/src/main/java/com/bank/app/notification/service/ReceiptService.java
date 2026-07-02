package com.bank.app.notification.service;

import org.springframework.stereotype.Service;

import com.bank.app.notification.repository.ReceiptRepository;

import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class ReceiptService {

  private ReceiptRepository receiptRepository;

}
