package com.bank.app.account.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bank.app.account.dto.FlagAccountRequest;
import com.bank.app.account.dto.RiskContextResponse;
import com.bank.app.account.service.AccountService;

import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/internal/accounts")
@AllArgsConstructor
public class InternalAccountController {

  private final AccountService accountService;

  @GetMapping("/{id}/risk-context")
  public ResponseEntity<RiskContextResponse> getRiskContext(@PathVariable UUID id) {
    return ResponseEntity.ok(accountService.getRiskContext(id));
  }

  @PostMapping("/{id}/flag")
  public ResponseEntity<Void> flagAccount(@PathVariable UUID id, @RequestBody FlagAccountRequest request) {
    accountService.flagAccount(id, request);
    return ResponseEntity.noContent().build();
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  public ResponseEntity<String> handleNotFound(IllegalArgumentException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
  }
}
