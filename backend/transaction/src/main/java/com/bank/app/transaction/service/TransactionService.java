package com.bank.app.transaction.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import com.bank.app.transaction.client.AccountClient;
import com.bank.app.transaction.client.FraudClient;
import com.bank.app.transaction.dto.AdminTransferResponse;
import com.bank.app.transaction.dto.CreateTransferRequest;
import com.bank.app.transaction.dto.FlagAccountRequest;
import com.bank.app.transaction.dto.FraudReason;
import com.bank.app.transaction.dto.RiskContextResponse;
import com.bank.app.transaction.dto.TransferResponse;
import com.bank.app.transaction.entity.ProcessedEvent;
import com.bank.app.transaction.entity.Transaction;
import com.bank.app.transaction.enums.TransactionStatus;
import com.bank.app.transaction.event.CreditCompletedEvent;
import com.bank.app.transaction.event.CreditFailedEvent;
import com.bank.app.transaction.event.DebitCompletedEvent;
import com.bank.app.transaction.event.DebitFailedEvent;
import com.bank.app.transaction.kafka.TransactionEventProducer;
import com.bank.app.transaction.repository.ProcessedEventRepository;
import com.bank.app.transaction.repository.TransactionRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class TransactionService {

  private static final String FRAUD_SERVICE_UNAVAILABLE_MODEL_VERSION = "fraud-service-unavailable";

  private static final String ACTIVE_ACCOUNT_STATUS = "ACTIVE";
  private static final String UNDER_REVIEW_ACCOUNT_STATUS = "UNDER_REVIEW";
  private static final String BLOCK_DECISION = "BLOCK";
  private static final String ABSOLUTE_CAP_REASON_CODE = "ABSOLUTE_CAP";
  private static final String GENERIC_BLOCK_REASON = "Transfer blocked by fraud checks";
  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

  private final TransactionRepository transactionRepository;
  private final ProcessedEventRepository processedEventRepository;
  private final TransactionEventProducer eventProducer;
  private final AccountClient accountClient;
  private final FraudClient fraudClient;
  private final FraudFeatureBuilder fraudFeatureBuilder;
  private final BigDecimal fallbackAbsoluteCap;

  public TransactionService(
      TransactionRepository transactionRepository,
      ProcessedEventRepository processedEventRepository,
      TransactionEventProducer eventProducer,
      AccountClient accountClient,
      FraudClient fraudClient,
      FraudFeatureBuilder fraudFeatureBuilder,
      @Value("${fraud.fallback.absolute-cap:10000}") BigDecimal fallbackAbsoluteCap) {
    this.transactionRepository = transactionRepository;
    this.processedEventRepository = processedEventRepository;
    this.eventProducer = eventProducer;
    this.accountClient = accountClient;
    this.fraudClient = fraudClient;
    this.fraudFeatureBuilder = fraudFeatureBuilder;
    this.fallbackAbsoluteCap = fallbackAbsoluteCap;
  }

  @Transactional
  public TransferResponse initiateTransfer(CreateTransferRequest request) {
    if (request.senderAccountId().equals(request.recipientAccountId())) {
      throw new IllegalArgumentException("Sender and recipient accounts must be different");
    }

    if (request.idempotencyKey() != null) {
      var existing = transactionRepository.findByIdempotencyKey(request.idempotencyKey());
      if (existing.isPresent()) {
        return TransferResponse.from(existing.get());
      }
    }

    var sender = fetchRiskContext(request.senderAccountId());
    ensureSenderActive(sender);
    var recipient = fetchRiskContext(request.recipientAccountId());

    var now = Instant.now();
    var features = fraudFeatureBuilder.build(request, sender, recipient, now);
    var assessment = fraudClient.score(features);

    var transaction = new Transaction();
    transaction.setAmount(request.amount());
    transaction.setSenderID(request.senderAccountId());
    transaction.setRecipientID(request.recipientAccountId());
    transaction.setIdempotencyKey(request.idempotencyKey());
    transaction.setFraudCheckedAt(now);

    if (assessment.isPresent()) {
      var result = assessment.get();
      transaction.setFraudScore(result.score());
      transaction.setFraudReasons(serializeReasons(result.reasons()));
      transaction.setFraudModelVersion(result.modelVersion());

      if (BLOCK_DECISION.equalsIgnoreCase(result.decision())) {
        return blockTransfer(transaction, result.reasons(), result.score());
      }
    } else {
      log.warn("Fraud service unavailable; applying the local absolute cap of {} to a transfer of {}",
          fallbackAbsoluteCap, request.amount());
      transaction.setFraudModelVersion(FRAUD_SERVICE_UNAVAILABLE_MODEL_VERSION);

      if (request.amount().compareTo(fallbackAbsoluteCap) >= 0) {
        var reasons = List.of(new FraudReason(
            ABSOLUTE_CAP_REASON_CODE,
            "Transfer amount " + request.amount().toPlainString()
                + " TND reaches the absolute cap of " + fallbackAbsoluteCap.toPlainString()
                + " TND while the fraud service is unavailable."));
        transaction.setFraudScore(1.0);
        transaction.setFraudReasons(serializeReasons(reasons));
        return blockTransfer(transaction, reasons, 1.0);
      }

      transaction.setFraudReasons(serializeReasons(List.of()));
    }

    transaction.setTransactionStatus(TransactionStatus.PENDING);
    var saved = transactionRepository.save(transaction);

    eventProducer.publishTransferStarted(saved.getId(), saved.getSenderID(), saved.getRecipientID(), saved.getAmount());
    eventProducer.publishDebitRequest(saved.getSenderID(), saved.getId(), saved.getAmount());

    return TransferResponse.from(saved);
  }

  private RiskContextResponse fetchRiskContext(UUID accountId) {
    RiskContextResponse context;
    try {
      context = accountClient.getRiskContext(accountId);
    } catch (RestClientException e) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
          "Account service unavailable while loading account " + accountId, e);
    }
    if (context == null) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
          "Account service returned no risk context for account " + accountId);
    }
    return context;
  }

  private void ensureSenderActive(RiskContextResponse sender) {
    if (ACTIVE_ACCOUNT_STATUS.equals(sender.status())) {
      return;
    }
    if (UNDER_REVIEW_ACCOUNT_STATUS.equals(sender.status())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Sender account is under review");
    }
    throw new ResponseStatusException(HttpStatus.CONFLICT,
        "Sender account is not active (status " + sender.status() + ")");
  }

  private TransferResponse blockTransfer(Transaction transaction, List<FraudReason> reasons, double score) {
    transaction.setTransactionStatus(TransactionStatus.FRAUD_BLOCKED);
    var saved = transactionRepository.save(transaction);

    var joinedReason = joinMessages(reasons);
    try {
      accountClient.flagAccount(saved.getSenderID(),
          new FlagAccountRequest(saved.getId(), joinedReason, score));
    } catch (RestClientException e) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
          "Account service unavailable while flagging the sender account", e);
    }

    eventProducer.publishTransferBlocked(saved.getId(), saved.getSenderID(), saved.getRecipientID(),
        saved.getAmount(), joinedReason, score);

    return TransferResponse.from(saved);
  }

  private static String serializeReasons(List<FraudReason> reasons) {
    try {
      return OBJECT_MAPPER.writeValueAsString(reasons == null ? List.of() : reasons);
    } catch (JacksonException e) {
      throw new IllegalStateException("Failed to serialize fraud reasons", e);
    }
  }

  private static String joinMessages(List<FraudReason> reasons) {
    if (reasons == null || reasons.isEmpty()) {
      return GENERIC_BLOCK_REASON;
    }
    var joined = reasons.stream()
        .filter(Objects::nonNull)
        .map(FraudReason::message)
        .filter(Objects::nonNull)
        .collect(Collectors.joining("; "));
    return joined.isBlank() ? GENERIC_BLOCK_REASON : joined;
  }

  @Transactional
  public void onDebitCompleted(DebitCompletedEvent event) {
    var processedKey = event.transferId() + ":debit-completed";
    if (processedEventRepository.existsById(processedKey)) {
      return;
    }

    var transaction = transactionRepository.findById(event.transferId()).orElse(null);
    if (transaction == null || transaction.getTransactionStatus() != TransactionStatus.PENDING) {
      return;
    }

    processedEventRepository.save(new ProcessedEvent(processedKey));
    eventProducer.publishCreditRequest(transaction.getRecipientID(), event.transferId(), transaction.getAmount());
  }

  @Transactional
  public void onDebitFailed(DebitFailedEvent event) {
    var processedKey = event.transferId() + ":debit-failed";
    if (processedEventRepository.existsById(processedKey)) {
      return;
    }

    var transaction = transactionRepository.findById(event.transferId()).orElse(null);
    if (transaction == null || transaction.getTransactionStatus() != TransactionStatus.PENDING) {
      return;
    }

    processedEventRepository.save(new ProcessedEvent(processedKey));
    transaction.setTransactionStatus(TransactionStatus.FAILED);
    transactionRepository.save(transaction);

    eventProducer.publishTransferFailed(
        transaction.getId(), transaction.getSenderID(), transaction.getRecipientID(),
        transaction.getAmount(), event.reason());
  }

  @Transactional
  public void onCreditCompleted(CreditCompletedEvent event) {
    var processedKey = event.transferId() + ":credit-completed";
    if (processedEventRepository.existsById(processedKey)) {
      return;
    }

    var transaction = transactionRepository.findById(event.transferId()).orElse(null);
    if (transaction == null || transaction.getTransactionStatus() != TransactionStatus.PENDING) {
      return;
    }

    processedEventRepository.save(new ProcessedEvent(processedKey));
    transaction.setTransactionStatus(TransactionStatus.COMPLETED);
    transactionRepository.save(transaction);

    eventProducer.publishTransferCompleted(
        transaction.getId(), transaction.getSenderID(), transaction.getRecipientID(), transaction.getAmount());
  }

  @Transactional
  public void onCreditFailed(CreditFailedEvent event) {
    var processedKey = event.transferId() + ":credit-failed";
    if (processedEventRepository.existsById(processedKey)) {
      return;
    }

    var transaction = transactionRepository.findById(event.transferId()).orElse(null);
    if (transaction == null || transaction.getTransactionStatus() != TransactionStatus.PENDING) {
      return;
    }

    processedEventRepository.save(new ProcessedEvent(processedKey));
    transaction.setTransactionStatus(TransactionStatus.FAILED);
    transactionRepository.save(transaction);

    eventProducer.publishDebitReversalRequested(transaction.getSenderID(), transaction.getId(),
        transaction.getAmount());

    eventProducer.publishTransferFailed(
        transaction.getId(), transaction.getSenderID(), transaction.getRecipientID(),
        transaction.getAmount(), event.reason());
  }

  @Transactional(readOnly = true)
  public TransferResponse getTransferById(UUID id) {
    var transaction = transactionRepository.findById(id)
        .orElseThrow(() -> new IllegalArgumentException("Transfer not found"));
    return TransferResponse.from(transaction);
  }

  @Transactional(readOnly = true)
  public Page<TransferResponse> getTransfersByAccount(UUID accountId, Pageable pageable) {
    return transactionRepository
        .findBySenderIDOrRecipientIDOrderByCreatedAtDesc(accountId, accountId, pageable)
        .map(TransferResponse::from);
  }

  @Transactional(readOnly = true)
  public Page<AdminTransferResponse> searchTransfers(
      UUID accountId, TransactionStatus status, Pageable pageable) {
    return transactionRepository.search(accountId, status, pageable)
        .map(AdminTransferResponse::from);
  }

  @Transactional(readOnly = true)
  public AdminTransferResponse getAdminTransferById(UUID id) {
    var transaction = transactionRepository.findById(id)
        .orElseThrow(() -> new IllegalArgumentException("Transfer not found"));
    return AdminTransferResponse.from(transaction);
  }
}
