package com.bank.app.transaction.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.bank.app.transaction.dto.CreateTransferRequest;
import com.bank.app.transaction.dto.FraudFeatures;
import com.bank.app.transaction.dto.RiskContextResponse;
import com.bank.app.transaction.enums.TransactionStatus;
import com.bank.app.transaction.repository.TransactionRepository;

/**
 * Builds the feature vector sent to the fraud service.
 *
 * <p>All history windows are prior-only: the transfer being scored has not
 * been persisted yet, so plain repository aggregates over the sender's
 * history never include it. {@code FRAUD_BLOCKED} transfers are excluded from
 * velocity and average features because they never moved money.</p>
 */
@Service
public class FraudFeatureBuilder {

  public static final String DEFAULT_TIME_ZONE_ID = "Africa/Tunis";
  public static final ZoneId DEFAULT_TIME_ZONE = ZoneId.of(DEFAULT_TIME_ZONE_ID);

  private static final TransactionStatus EXCLUDED_STATUS = TransactionStatus.FRAUD_BLOCKED;

  private final TransactionRepository transactionRepository;
  private final ZoneId timeZone;

  public FraudFeatureBuilder(TransactionRepository transactionRepository,
      @Value("${fraud.time-zone:" + DEFAULT_TIME_ZONE_ID + "}") String timeZone) {
    this.transactionRepository = transactionRepository;
    this.timeZone = ZoneId.of(timeZone);
  }

  public FraudFeatures build(CreateTransferRequest request, RiskContextResponse sender,
      RiskContextResponse recipient, Instant now) {
    UUID senderId = request.senderAccountId();
    UUID recipientId = request.recipientAccountId();

    Instant since24h = now.minus(24, ChronoUnit.HOURS);
    Instant since30d = now.minus(30, ChronoUnit.DAYS);

    int txCountLast24h = (int) transactionRepository
        .countBySenderIDAndCreatedAtGreaterThanEqualAndTransactionStatusNot(
            senderId, since24h, EXCLUDED_STATUS);
    int distinctRecipientsLast24h = (int) transactionRepository
        .countDistinctRecipientsBySenderIdSince(senderId, since24h, EXCLUDED_STATUS);
    BigDecimal averageAmountLast30d = transactionRepository
        .averageAmountBySenderIdSince(senderId, since30d, EXCLUDED_STATUS);
    boolean isNewRecipient = !transactionRepository
        .existsBySenderIDAndRecipientID(senderId, recipientId);

    int accountAgeDays = (int) Math.max(0,
        ChronoUnit.DAYS.between(sender.createdAt(), now));

    var zonedNow = now.atZone(timeZone);
    int hourOfDay = zonedNow.getHour();
    int dayOfWeek = (int) Math.floorMod(zonedNow.toLocalDate().toEpochDay(), 7);

    return new FraudFeatures(
        // The entity id is generated when the transfer is persisted, after
        // scoring, so this is a correlation id for the scoring call.
        UUID.randomUUID(),
        senderId,
        recipientId,
        request.amount(),
        sender.balance(),
        accountAgeDays,
        hourOfDay,
        dayOfWeek,
        txCountLast24h,
        distinctRecipientsLast24h,
        averageAmountLast30d,
        isNewRecipient,
        recipient.balance());
  }
}
