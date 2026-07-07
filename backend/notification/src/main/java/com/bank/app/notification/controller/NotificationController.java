package com.bank.app.notification.controller;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;

import com.bank.app.notification.entity.Receipt;
import com.bank.app.notification.enums.NotificationStatus;
import com.bank.app.notification.repository.ReceiptRepository;

import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/notifications")
@AllArgsConstructor
public class NotificationController {

  private final ReceiptRepository receiptRepository;

  @GetMapping
  public ResponseEntity<Page<Receipt>> getNotifications(
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) NotificationStatus status,
      Pageable pageable) {
    if (accountId != null) {
      return ResponseEntity.ok(receiptRepository.findByAccountId(accountId, pageable));
    }
    if (status != null) {
      return ResponseEntity.ok(receiptRepository.findByStatus(status, pageable));
    }
    return ResponseEntity.ok(Page.empty());
  }

  @GetMapping("/{id}")
  public ResponseEntity<Receipt> getNotification(@PathVariable UUID id) {
    var receipt = receiptRepository.findById(id)
        .orElseThrow(() -> new IllegalArgumentException("Notification not found"));
    return ResponseEntity.ok(receipt);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  public ResponseEntity<String> handleNotFound(IllegalArgumentException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
  }
}
