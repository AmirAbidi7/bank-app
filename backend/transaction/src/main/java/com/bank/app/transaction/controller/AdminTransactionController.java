package com.bank.app.transaction.controller;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bank.app.transaction.dto.AdminTransferResponse;
import com.bank.app.transaction.enums.TransactionStatus;
import com.bank.app.transaction.service.TransactionService;

import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/admin/transfers")
@AllArgsConstructor
public class AdminTransactionController {

  private final TransactionService transactionService;

  @GetMapping
  public ResponseEntity<Page<AdminTransferResponse>> getTransfers(
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) TransactionStatus status,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
    return ResponseEntity.ok(transactionService.searchTransfers(accountId, status, pageable));
  }

  @GetMapping("/{id}")
  public ResponseEntity<AdminTransferResponse> getTransfer(@PathVariable UUID id) {
    return ResponseEntity.ok(transactionService.getAdminTransferById(id));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  public ResponseEntity<String> handleNotFound(IllegalArgumentException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
  }
}
