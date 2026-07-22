package com.bank.app.account.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bank.app.account.dto.AccountCardResponse;
import com.bank.app.account.dto.AccountDetails;
import com.bank.app.account.dto.AccountUserIdResponse;
import com.bank.app.account.dto.BalanceResponse;
import com.bank.app.account.dto.CashOperationRequest;
import com.bank.app.account.dto.CashOperationResponse;
import com.bank.app.account.dto.CreateAccountRequest;
import com.bank.app.account.repository.CashOperationRepository;
import com.bank.app.account.service.AccountService;
import com.bank.app.auth.JwtAuthFilter.JwtPrincipal;

import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/accounts")
@AllArgsConstructor
public class AccountController {

  private final AccountService accountService;
  private final CashOperationRepository cashOperationRepository;

  @PostMapping
  public ResponseEntity<AccountDetails> createAccount(@Valid @RequestBody CreateAccountRequest request,
      @AuthenticationPrincipal JwtPrincipal principal) {
    var response = accountService.createAccount(request, principal.userId());
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @GetMapping
  public ResponseEntity<List<AccountDetails>> getAccounts(@AuthenticationPrincipal JwtPrincipal principal) {
    var response = accountService.getAccountsByUser(principal.userId());
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{id}")
  public ResponseEntity<AccountDetails> getAccount(@PathVariable UUID id,
      @AuthenticationPrincipal JwtPrincipal principal) {
    var response = accountService.getAccountById(id, principal.userId());
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{id}/balance")
  public ResponseEntity<BalanceResponse> getBalance(@PathVariable UUID id,
      @AuthenticationPrincipal JwtPrincipal principal) {
    var response = accountService.getBalance(id, principal.userId());
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{id}/user-id")
  public ResponseEntity<AccountUserIdResponse> getUserId(@PathVariable UUID id) {
    var response = accountService.getUserId(id);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/{id}/deposit")
  public ResponseEntity<CashOperationResponse> deposit(@PathVariable UUID id,
      @Valid @RequestBody CashOperationRequest request) {
    var response = accountService.deposit(id, request);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/{id}/withdraw")
  public ResponseEntity<CashOperationResponse> withdraw(@PathVariable UUID id,
      @Valid @RequestBody CashOperationRequest request) {
    var response = accountService.withdraw(id, request);
    return ResponseEntity.ok(response);
  }

  @GetMapping("/by-card/{cardNumber}")
  public ResponseEntity<AccountCardResponse> getAccountByCardNumber(@PathVariable String cardNumber) {
    var response = accountService.getAccountIdByCardNumber(cardNumber);
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{id}/cash-operations")
  public ResponseEntity<Page<CashOperationResponse>> getCashOperations(@PathVariable UUID id, Pageable pageable) {
    var page = cashOperationRepository.findByAccountId(id, pageable)
        .map(CashOperationResponse::fromEntity);
    return ResponseEntity.ok(page);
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
