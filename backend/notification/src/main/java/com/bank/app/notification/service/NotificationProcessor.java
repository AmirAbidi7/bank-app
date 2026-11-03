package com.bank.app.notification.service;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bank.app.notification.client.AccountClient;
import com.bank.app.notification.entity.ProcessedEvent;
import com.bank.app.notification.entity.Receipt;
import com.bank.app.notification.enums.NotificationStatus;
import com.bank.app.notification.event.CashDepositedEvent;
import com.bank.app.notification.event.CashWithdrawnEvent;
import com.bank.app.notification.event.TransferBlockedEvent;
import com.bank.app.notification.event.TransferCompletedEvent;
import com.bank.app.notification.event.TransferFailedEvent;
import com.bank.app.notification.repository.ProcessedEventRepository;
import com.bank.app.notification.repository.ReceiptRepository;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@AllArgsConstructor
@Slf4j
public class NotificationProcessor {

  private final AccountClient accountClient;
  private final JavaMailSender mailSender;
  private final ReceiptRepository receiptRepository;
  private final ProcessedEventRepository processedEventRepository;

  @KafkaListener(topics = "transfer-completed", groupId = "notification-service")
  public void onTransferCompleted(TransferCompletedEvent event) {
    processOutcome(event.transferId(), event.senderId(), event.recipientId(),
        event.amount(), true, null);
  }

  @KafkaListener(topics = "transfer-failed", groupId = "notification-service")
  public void onTransferFailed(TransferFailedEvent event) {
    processOutcome(event.transferId(), event.senderId(), event.recipientId(),
        event.amount(), false, event.reason());
  }

  @KafkaListener(topics = "transfer-blocked", groupId = "notification-service")
  public void onTransferBlocked(TransferBlockedEvent event) {
    String key = event.transferId() + ":notification-blocked";
    if (processedEventRepository.existsById(key)) {
      return;
    }

    String email;
    try {
      email = accountClient.getEmail(event.senderId());
    } catch (IllegalArgumentException e) {
      log.warn("Failed to resolve sender email for blocked transfer {}", event.transferId());
      return;
    }

    sendBlockedEmail(event.transferId(), event.senderId(), email, event.amount(), event.reason());
    processedEventRepository.save(new ProcessedEvent(key));
  }

  private void sendBlockedEmail(UUID transferId, UUID accountId, String email, BigDecimal amount, String reason) {
    Receipt receipt = new Receipt();
    receipt.setTransferId(transferId);
    receipt.setAccountId(accountId);
    receipt.setRecipientEmail(email);
    receipt.setAmount(amount);

    try {
      var message = new SimpleMailMessage();
      message.setTo(email);
      message.setSubject("Transfer blocked");
      message.setText(buildBlockedBody(amount, reason));
      mailSender.send(message);
      receipt.setStatus(NotificationStatus.SENT);
    } catch (MailException e) {
      log.warn("Failed to send email to {}: {}", email, e.getMessage());
      receipt.setStatus(NotificationStatus.FAILED);
      receipt.setFailureReason(e.getMessage());
    }

    receiptRepository.save(receipt);
  }

  private String buildBlockedBody(BigDecimal amount, String reason) {
    var body = "Your transfer of $" + amount.toPlainString() + " was blocked by the fraud detection system.";
    if (reason != null && !reason.isBlank()) {
      body = body + " Reason: " + reason;
    }
    return body;
  }

  @KafkaListener(topics = "cash-deposited", groupId = "notification-service")
  public void onCashDeposited(CashDepositedEvent event) {
    processCashOperation(event.operationId(), event.accountId(), event.amount(), "deposited");
  }

  @KafkaListener(topics = "cash-withdrawn", groupId = "notification-service")
  public void onCashWithdrawn(CashWithdrawnEvent event) {
    processCashOperation(event.operationId(), event.accountId(), event.amount(), "withdrawn");
  }

  private void processCashOperation(UUID operationId, UUID accountId, BigDecimal amount, String verb) {
    String key = operationId + ":cash-" + verb;

    if (processedEventRepository.existsById(key)) {
      return;
    }

    String email;
    try {
      email = accountClient.getEmail(accountId);
    } catch (IllegalArgumentException e) {
      log.warn("Failed to resolve email for cash {} {}: {}", verb, operationId, e.getMessage());
      return;
    }

    Receipt receipt = new Receipt();
    receipt.setAccountId(accountId);
    receipt.setRecipientEmail(email);
    receipt.setAmount(amount);

    try {
      var message = new SimpleMailMessage();
      message.setTo(email);
      message.setSubject("Cash " + verb);
      message.setText("$" + amount.toPlainString() + " " + verb + ".");
      mailSender.send(message);
      receipt.setStatus(NotificationStatus.SENT);
    } catch (MailException e) {
      log.warn("Failed to send email to {}: {}", email, e.getMessage());
      receipt.setStatus(NotificationStatus.FAILED);
      receipt.setFailureReason(e.getMessage());
    }

    receiptRepository.save(receipt);
    processedEventRepository.save(new ProcessedEvent(key));
  }

  @Transactional
  public void processOutcome(UUID transferId, UUID senderId, UUID recipientId,
      BigDecimal amount, boolean success, String failureReason) {
    String suffix = success ? "notification-completed" : "notification-failed";
    String key = transferId + ":" + suffix;

    if (processedEventRepository.existsById(key)) {
      return;
    }

    String senderEmail;
    try {
      senderEmail = accountClient.getEmail(senderId);
    } catch (IllegalArgumentException e) {
      log.warn("Failed to resolve sender email for transfer {}: {}", transferId, e.getMessage());
      return;
    }

    notify(transferId, senderId, senderEmail, amount, success, failureReason, true);

    if (success) {
      String recipientEmail;
      try {
        recipientEmail = accountClient.getEmail(recipientId);
      } catch (IllegalArgumentException e) {
        log.warn("Failed to resolve recipient email for transfer {}: {}", transferId, e.getMessage());
        processedEventRepository.save(new ProcessedEvent(key));
        return;
      }
      notify(transferId, recipientId, recipientEmail, amount, true, null, false);
    }

    processedEventRepository.save(new ProcessedEvent(key));
  }

  private void notify(UUID transferId, UUID accountId, String email, BigDecimal amount,
      boolean success, String failureReason, boolean isSender) {
    Receipt receipt = new Receipt();
    receipt.setTransferId(transferId);
    receipt.setAccountId(accountId);
    receipt.setRecipientEmail(email);
    receipt.setAmount(amount);

    try {
      var message = new SimpleMailMessage();
      message.setTo(email);
      message.setSubject(success ? "Transfer confirmation" : "Transfer failed");
      message.setText(buildBody(amount, success, failureReason, isSender));
      mailSender.send(message);
      receipt.setStatus(NotificationStatus.SENT);
    } catch (MailException e) {
      log.warn("Failed to send email to {}: {}", email, e.getMessage());
      receipt.setStatus(NotificationStatus.FAILED);
      receipt.setFailureReason(e.getMessage());
    }

    receiptRepository.save(receipt);
  }

  private String buildBody(BigDecimal amount, boolean success, String failureReason, boolean isSender) {
    if (success) {
      if (isSender) {
        return "You sent $" + amount.toPlainString() + ".";
      }
      return "You received $" + amount.toPlainString() + ".";
    }
    return "Your transfer of $" + amount.toPlainString() + " did not go through."
        + (failureReason != null ? " Reason: " + failureReason : "");
  }
}
