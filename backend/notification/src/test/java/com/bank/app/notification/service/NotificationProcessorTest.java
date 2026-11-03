package com.bank.app.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.bank.app.notification.client.AccountClient;
import com.bank.app.notification.entity.ProcessedEvent;
import com.bank.app.notification.entity.Receipt;
import com.bank.app.notification.enums.NotificationStatus;
import com.bank.app.notification.event.CashDepositedEvent;
import com.bank.app.notification.event.CashWithdrawnEvent;
import com.bank.app.notification.event.TransferBlockedEvent;
import com.bank.app.notification.repository.ProcessedEventRepository;
import com.bank.app.notification.repository.ReceiptRepository;

@ExtendWith(MockitoExtension.class)
class NotificationProcessorTest {

  @Mock
  private AccountClient accountClient;

  @Mock
  private JavaMailSender mailSender;

  @Mock
  private ReceiptRepository receiptRepository;

  @Mock
  private ProcessedEventRepository processedEventRepository;

  @InjectMocks
  private NotificationProcessor notificationProcessor;

  private UUID transferId;
  private UUID senderId;
  private UUID recipientId;
  private UUID operationId;
  private BigDecimal amount;

  @BeforeEach
  void setUp() {
    transferId = UUID.randomUUID();
    senderId = UUID.randomUUID();
    recipientId = UUID.randomUUID();
    operationId = UUID.randomUUID();
    amount = new BigDecimal("50.00");
  }

  // ──────────────────────────────────────────────
  // onTransferCompleted
  // ──────────────────────────────────────────────

  @Test
  void onTransferCompleted_happyPath_sendsBothEmails() {
    when(processedEventRepository.existsById(transferId + ":notification-completed")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("sender@example.com");
    when(accountClient.getEmail(recipientId)).thenReturn("recipient@example.com");

    notificationProcessor.processOutcome(transferId, senderId, recipientId, amount, true, null);

    verify(processedEventRepository).save(argThat(pe -> pe.getKey().equals(transferId + ":notification-completed")));

    ArgumentCaptor<Receipt> captor = ArgumentCaptor.forClass(Receipt.class);
    verify(receiptRepository, times(2)).save(captor.capture());
    var receipts = captor.getAllValues();
    assertThat(receipts).hasSize(2);
    assertThat(receipts).allMatch(r -> r.getTransferId().equals(transferId));
    assertThat(receipts).allMatch(r -> r.getStatus() == NotificationStatus.SENT);
  }

  @Test
  void onTransferCompleted_senderEmailNotFound_doesNothing() {
    when(processedEventRepository.existsById(transferId + ":notification-completed")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenThrow(new IllegalArgumentException("Account not found"));

    notificationProcessor.processOutcome(transferId, senderId, recipientId, amount, true, null);

    verify(processedEventRepository, never()).save(any());
    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }

  @Test
  void onTransferCompleted_mailException_marksReceiptFailed() {
    when(processedEventRepository.existsById(transferId + ":notification-completed")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("sender@example.com");
    when(accountClient.getEmail(recipientId)).thenReturn("recipient@example.com");
    doThrow(new MailException("SMTP down") {}).when(mailSender).send(any(SimpleMailMessage.class));

    notificationProcessor.processOutcome(transferId, senderId, recipientId, amount, true, null);

    ArgumentCaptor<Receipt> captor = ArgumentCaptor.forClass(Receipt.class);
    verify(receiptRepository, times(2)).save(captor.capture());
    var receipts = captor.getAllValues();
    assertThat(receipts).hasSize(2);
    assertThat(receipts).allMatch(r -> r.getStatus() == NotificationStatus.FAILED);
    assertThat(receipts).allMatch(r -> r.getFailureReason().contains("SMTP down"));
  }

  @Test
  void onTransferCompleted_alreadyProcessed_isNoOp() {
    when(processedEventRepository.existsById(transferId + ":notification-completed")).thenReturn(true);

    notificationProcessor.processOutcome(transferId, senderId, recipientId, amount, true, null);

    verify(accountClient, never()).getEmail(any());
    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }

  // ──────────────────────────────────────────────
  // onTransferFailed
  // ──────────────────────────────────────────────

  @Test
  void onTransferFailed_happyPath_sendsOnlySenderEmail() {
    when(processedEventRepository.existsById(transferId + ":notification-failed")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("sender@example.com");

    notificationProcessor.processOutcome(transferId, senderId, recipientId, amount, false, "Insufficient funds");

    verify(processedEventRepository).save(argThat(pe -> pe.getKey().equals(transferId + ":notification-failed")));

    ArgumentCaptor<Receipt> captor = ArgumentCaptor.forClass(Receipt.class);
    verify(receiptRepository).save(captor.capture());
    var receipt = captor.getValue();
    assertThat(receipt.getAccountId()).isEqualTo(senderId);
    assertThat(receipt.getTransferId()).isEqualTo(transferId);
    assertThat(receipt.getStatus()).isEqualTo(NotificationStatus.SENT);
  }

  @Test
  void onTransferFailed_senderEmailNotFound_doesNothing() {
    when(processedEventRepository.existsById(transferId + ":notification-failed")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenThrow(new IllegalArgumentException("Account not found"));

    notificationProcessor.processOutcome(transferId, senderId, recipientId, amount, false, "Insufficient funds");

    verify(processedEventRepository, never()).save(any());
    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }

  @Test
  void onTransferFailed_alreadyProcessed_isNoOp() {
    when(processedEventRepository.existsById(transferId + ":notification-failed")).thenReturn(true);

    notificationProcessor.processOutcome(transferId, senderId, recipientId, amount, false, "Insufficient funds");

    verify(accountClient, never()).getEmail(any());
    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }

  @Test
  void onTransferFailed_mailException_marksReceiptFailed() {
    when(processedEventRepository.existsById(transferId + ":notification-failed")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("sender@example.com");
    doThrow(new MailException("Bad address") {}).when(mailSender).send(any(SimpleMailMessage.class));

    notificationProcessor.processOutcome(transferId, senderId, recipientId, amount, false, "Overdraft");

    ArgumentCaptor<Receipt> captor = ArgumentCaptor.forClass(Receipt.class);
    verify(receiptRepository).save(captor.capture());
    var receipt = captor.getValue();
    assertThat(receipt.getStatus()).isEqualTo(NotificationStatus.FAILED);
    assertThat(receipt.getAccountId()).isEqualTo(senderId);
    assertThat(receipt.getFailureReason()).contains("Bad address");
  }

  // ──────────────────────────────────────────────
  // onTransferBlocked
  // ──────────────────────────────────────────────

  @Test
  void onTransferBlocked_happyPath_sendsOnlySenderEmailWithReason() {
    when(processedEventRepository.existsById(transferId + ":notification-blocked")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("blocked-sender@example.com");

    notificationProcessor.onTransferBlocked(
        new TransferBlockedEvent(transferId, senderId, recipientId, amount, "Too many transfers", 0.93));

    verify(processedEventRepository).save(argThat(pe -> pe.getKey().equals(transferId + ":notification-blocked")));

    ArgumentCaptor<Receipt> receiptCaptor = ArgumentCaptor.forClass(Receipt.class);
    verify(receiptRepository).save(receiptCaptor.capture());
    var receipt = receiptCaptor.getValue();
    assertThat(receipt.getTransferId()).isEqualTo(transferId);
    assertThat(receipt.getAccountId()).isEqualTo(senderId);
    assertThat(receipt.getStatus()).isEqualTo(NotificationStatus.SENT);

    ArgumentCaptor<SimpleMailMessage> mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(mailSender, times(1)).send(mailCaptor.capture());
    var message = mailCaptor.getValue();
    assertThat(message.getSubject()).isEqualTo("Transfer blocked");
    assertThat(message.getText()).contains("Too many transfers");
  }

  @Test
  void onTransferBlocked_doesNotEmailRecipient() {
    when(processedEventRepository.existsById(transferId + ":notification-blocked")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("blocked-sender@example.com");

    notificationProcessor.onTransferBlocked(
        new TransferBlockedEvent(transferId, senderId, recipientId, amount, "Drains balance", 0.93));

    verify(accountClient, never()).getEmail(recipientId);
    verify(receiptRepository, never()).save(argThat(r -> r.getAccountId().equals(recipientId)));
  }

  @Test
  void onTransferBlocked_alreadyProcessed_isNoOp() {
    when(processedEventRepository.existsById(transferId + ":notification-blocked")).thenReturn(true);

    notificationProcessor.onTransferBlocked(
        new TransferBlockedEvent(transferId, senderId, recipientId, amount, "Too many transfers", 0.93));

    verify(accountClient, never()).getEmail(any());
    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }

  @Test
  void onTransferBlocked_senderEmailNotFound_doesNothing() {
    when(processedEventRepository.existsById(transferId + ":notification-blocked")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenThrow(new IllegalArgumentException("Account not found"));

    notificationProcessor.onTransferBlocked(
        new TransferBlockedEvent(transferId, senderId, recipientId, amount, "Too many transfers", 0.93));

    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }

  // ──────────────────────────────────────────────
  // onCashDeposited
  // ──────────────────────────────────────────────

  @Test
  void onCashDeposited_happyPath_sendsOneEmail() {
    when(processedEventRepository.existsById(operationId + ":cash-deposited")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("user@example.com");

    notificationProcessor.onCashDeposited(new CashDepositedEvent(senderId, operationId, amount, null));

    verify(processedEventRepository).save(argThat(pe -> pe.getKey().equals(operationId + ":cash-deposited")));

    ArgumentCaptor<Receipt> captor = ArgumentCaptor.forClass(Receipt.class);
    verify(receiptRepository).save(captor.capture());
    var receipt = captor.getValue();
    assertThat(receipt.getAccountId()).isEqualTo(senderId);
    assertThat(receipt.getAmount()).isEqualByComparingTo("50.00");
    assertThat(receipt.getStatus()).isEqualTo(NotificationStatus.SENT);
  }

  @Test
  void onCashDeposited_emailNotFound_doesNothing() {
    when(processedEventRepository.existsById(operationId + ":cash-deposited")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenThrow(new IllegalArgumentException("Account not found"));

    notificationProcessor.onCashDeposited(new CashDepositedEvent(senderId, operationId, amount, null));

    verify(processedEventRepository, never()).save(any());
    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }

  @Test
  void onCashDeposited_mailException_marksReceiptFailed() {
    when(processedEventRepository.existsById(operationId + ":cash-deposited")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("user@example.com");
    doThrow(new MailException("SMTP timeout") {}).when(mailSender).send(any(SimpleMailMessage.class));

    notificationProcessor.onCashDeposited(new CashDepositedEvent(senderId, operationId, amount, null));

    ArgumentCaptor<Receipt> captor = ArgumentCaptor.forClass(Receipt.class);
    verify(receiptRepository).save(captor.capture());
    var receipt = captor.getValue();
    assertThat(receipt.getStatus()).isEqualTo(NotificationStatus.FAILED);
    assertThat(receipt.getFailureReason()).contains("SMTP timeout");
  }

  @Test
  void onCashDeposited_alreadyProcessed_isNoOp() {
    when(processedEventRepository.existsById(operationId + ":cash-deposited")).thenReturn(true);

    notificationProcessor.onCashDeposited(new CashDepositedEvent(senderId, operationId, amount, null));

    verify(accountClient, never()).getEmail(any());
    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }

  // ──────────────────────────────────────────────
  // onCashWithdrawn
  // ──────────────────────────────────────────────

  @Test
  void onCashWithdrawn_happyPath_sendsOneEmail() {
    when(processedEventRepository.existsById(operationId + ":cash-withdrawn")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("user@example.com");

    notificationProcessor.onCashWithdrawn(new CashWithdrawnEvent(senderId, operationId, amount, null));

    verify(processedEventRepository).save(argThat(pe -> pe.getKey().equals(operationId + ":cash-withdrawn")));

    ArgumentCaptor<Receipt> captor = ArgumentCaptor.forClass(Receipt.class);
    verify(receiptRepository).save(captor.capture());
    var receipt = captor.getValue();
    assertThat(receipt.getAccountId()).isEqualTo(senderId);
    assertThat(receipt.getAmount()).isEqualByComparingTo("50.00");
    assertThat(receipt.getStatus()).isEqualTo(NotificationStatus.SENT);
  }

  @Test
  void onCashWithdrawn_emailNotFound_doesNothing() {
    when(processedEventRepository.existsById(operationId + ":cash-withdrawn")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenThrow(new IllegalArgumentException("Account not found"));

    notificationProcessor.onCashWithdrawn(new CashWithdrawnEvent(senderId, operationId, amount, null));

    verify(processedEventRepository, never()).save(any());
    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }

  @Test
  void onCashWithdrawn_mailException_marksReceiptFailed() {
    when(processedEventRepository.existsById(operationId + ":cash-withdrawn")).thenReturn(false);
    when(accountClient.getEmail(senderId)).thenReturn("user@example.com");
    doThrow(new MailException("Connection refused") {}).when(mailSender).send(any(SimpleMailMessage.class));

    notificationProcessor.onCashWithdrawn(new CashWithdrawnEvent(senderId, operationId, amount, null));

    ArgumentCaptor<Receipt> captor = ArgumentCaptor.forClass(Receipt.class);
    verify(receiptRepository).save(captor.capture());
    var receipt = captor.getValue();
    assertThat(receipt.getStatus()).isEqualTo(NotificationStatus.FAILED);
    assertThat(receipt.getFailureReason()).contains("Connection refused");
  }

  @Test
  void onCashWithdrawn_alreadyProcessed_isNoOp() {
    when(processedEventRepository.existsById(operationId + ":cash-withdrawn")).thenReturn(true);

    notificationProcessor.onCashWithdrawn(new CashWithdrawnEvent(senderId, operationId, amount, null));

    verify(accountClient, never()).getEmail(any());
    verify(mailSender, never()).send(any(SimpleMailMessage.class));
    verify(receiptRepository, never()).save(any());
  }
}
