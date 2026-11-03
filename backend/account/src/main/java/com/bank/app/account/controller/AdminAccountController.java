package com.bank.app.account.controller;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bank.app.account.dto.AdminAccountResponse;
import com.bank.app.account.dto.CashOperationResponse;
import com.bank.app.account.enums.AccountStatus;
import com.bank.app.account.repository.CashOperationRepository;
import com.bank.app.account.service.AccountService;

import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/admin/accounts")
@AllArgsConstructor
public class AdminAccountController {

  private final AccountService accountService;
  private final CashOperationRepository cashOperationRepository;

  @GetMapping
  public ResponseEntity<Page<AdminAccountResponse>> getAccounts(
      @RequestParam(required = false) AccountStatus status,
      @RequestParam(required = false) String q,
      @PageableDefault(size = 20) Pageable pageable) {
    return ResponseEntity.ok(accountService.searchAccounts(status, q, pageable));
  }

  @GetMapping("/{id}")
  public ResponseEntity<AdminAccountResponse> getAccount(@PathVariable UUID id) {
    return ResponseEntity.ok(accountService.getAdminAccount(id));
  }

  @GetMapping("/{id}/cash-operations")
  public ResponseEntity<Page<CashOperationResponse>> getCashOperations(@PathVariable UUID id, Pageable pageable) {
    var page = cashOperationRepository.findByAccountId(id, pageable)
        .map(CashOperationResponse::fromEntity);
    return ResponseEntity.ok(page);
  }

  @PostMapping("/{id}/clear-review")
  public ResponseEntity<AdminAccountResponse> clearReview(@PathVariable UUID id) {
    return ResponseEntity.ok(accountService.clearReview(id));
  }

  @PostMapping("/{id}/freeze")
  public ResponseEntity<AdminAccountResponse> freeze(@PathVariable UUID id) {
    return ResponseEntity.ok(accountService.adminFreeze(id));
  }

  @PostMapping("/{id}/unfreeze")
  public ResponseEntity<AdminAccountResponse> unfreeze(@PathVariable UUID id) {
    return ResponseEntity.ok(accountService.adminUnfreeze(id));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  public ResponseEntity<String> handleNotFound(IllegalArgumentException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
  }

  @ExceptionHandler(IllegalStateException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public ResponseEntity<String> handleBadRequest(IllegalStateException e) {
    return ResponseEntity.badRequest().body(e.getMessage());
  }
}
