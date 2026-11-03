package com.bank.app.transaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bank.app.transaction.dto.CreateTransferRequest;
import com.bank.app.transaction.dto.FraudFeatures;
import com.bank.app.transaction.dto.RiskContextResponse;
import com.bank.app.transaction.enums.TransactionStatus;
import com.bank.app.transaction.repository.TransactionRepository;

@ExtendWith(MockitoExtension.class)
class FraudFeatureBuilderTest {

  private static final Instant NOW = Instant.parse("2026-03-04T10:15:00Z");
  private static final UUID SENDER_ID = UUID.fromString("66666666-6666-6666-6666-666666666666");
  private static final UUID RECIPIENT_ID = UUID.fromString("77777777-7777-7777-7777-777777777777");
  private static final String TIME_ZONE = FraudFeatureBuilder.DEFAULT_TIME_ZONE_ID;

  @Mock
  private TransactionRepository transactionRepository;

  private FraudFeatureBuilder builder;

  @BeforeEach
  void setUp() {
    builder = new FraudFeatureBuilder(transactionRepository, TIME_ZONE);
  }

  private CreateTransferRequest request(String amount) {
    return new CreateTransferRequest(SENDER_ID, RECIPIENT_ID, new BigDecimal(amount), "idem-1");
  }

  private RiskContextResponse sender(String balance, Instant createdAt) {
    return new RiskContextResponse(SENDER_ID, "ACTIVE", new BigDecimal(balance), createdAt);
  }

  private RiskContextResponse recipient(String balance) {
    return new RiskContextResponse(RECIPIENT_ID, "ACTIVE", new BigDecimal(balance),
        NOW.minus(365, ChronoUnit.DAYS));
  }

  private void stubHistory(long count24h, long distinctRecipients, BigDecimal average, boolean priorRecipient) {
    stubHistory(NOW, count24h, distinctRecipients, average, priorRecipient);
  }

  private void stubHistory(Instant now, long count24h, long distinctRecipients, BigDecimal average,
      boolean priorRecipient) {
    when(transactionRepository.countBySenderIDAndCreatedAtGreaterThanEqualAndTransactionStatusNot(
        SENDER_ID, now.minus(24, ChronoUnit.HOURS), TransactionStatus.FRAUD_BLOCKED))
        .thenReturn(count24h);
    when(transactionRepository.countDistinctRecipientsBySenderIdSince(
        SENDER_ID, now.minus(24, ChronoUnit.HOURS), TransactionStatus.FRAUD_BLOCKED))
        .thenReturn(distinctRecipients);
    when(transactionRepository.averageAmountBySenderIdSince(
        SENDER_ID, now.minus(30, ChronoUnit.DAYS), TransactionStatus.FRAUD_BLOCKED))
        .thenReturn(average);
    when(transactionRepository.existsBySenderIDAndRecipientID(SENDER_ID, RECIPIENT_ID))
        .thenReturn(priorRecipient);
  }

  @Test
  void build_populatesEveryFeatureFromHistory() {
    stubHistory(3, 2, new BigDecimal("150.00"), true);

    FraudFeatures features = builder.build(
        request("2500.00"),
        sender("4000.00", NOW.minus(400, ChronoUnit.DAYS)),
        recipient("900.00"),
        NOW);

    assertThat(features.transferId()).isNotNull();
    assertThat(features.senderAccountId()).isEqualTo(SENDER_ID);
    assertThat(features.recipientAccountId()).isEqualTo(RECIPIENT_ID);
    assertThat(features.amount()).isEqualByComparingTo("2500.00");
    assertThat(features.senderBalance()).isEqualByComparingTo("4000.00");
    assertThat(features.senderAccountAgeDays()).isEqualTo(400);
    assertThat(features.hourOfDay()).isEqualTo(11);
    assertThat(features.dayOfWeek()).isEqualTo(6);
    assertThat(features.txCountLast24h()).isEqualTo(3);
    assertThat(features.distinctRecipientsLast24h()).isEqualTo(2);
    assertThat(features.avgAmountLast30d()).isEqualByComparingTo("150.00");
    assertThat(features.isNewRecipient()).isFalse();
    assertThat(features.recipientBalance()).isEqualByComparingTo("900.00");
  }

  @Test
  void build_queriesTwentyFourHourAndThirtyDayWindowsExcludingBlockedTransfers() {
    stubHistory(0, 0, null, true);

    builder.build(request("10.00"), sender("100.00", NOW.minus(1, ChronoUnit.DAYS)), recipient("5.00"), NOW);

    verify(transactionRepository).countBySenderIDAndCreatedAtGreaterThanEqualAndTransactionStatusNot(
        SENDER_ID, NOW.minus(24, ChronoUnit.HOURS), TransactionStatus.FRAUD_BLOCKED);
    verify(transactionRepository).countDistinctRecipientsBySenderIdSince(
        SENDER_ID, NOW.minus(24, ChronoUnit.HOURS), TransactionStatus.FRAUD_BLOCKED);
    verify(transactionRepository).averageAmountBySenderIdSince(
        SENDER_ID, NOW.minus(30, ChronoUnit.DAYS), TransactionStatus.FRAUD_BLOCKED);
  }

  @Test
  void build_velocityCountComesFromRepository() {
    stubHistory(4, 1, new BigDecimal("10.00"), true);

    FraudFeatures features = builder.build(
        request("50.00"), sender("100.00", NOW.minus(30, ChronoUnit.DAYS)), recipient("0"), NOW);

    assertThat(features.txCountLast24h()).isEqualTo(4);
  }

  @Test
  void build_distinctRecipientsComeFromRepository() {
    stubHistory(5, 3, new BigDecimal("10.00"), true);

    FraudFeatures features = builder.build(
        request("50.00"), sender("100.00", NOW.minus(30, ChronoUnit.DAYS)), recipient("0"), NOW);

    assertThat(features.distinctRecipientsLast24h()).isEqualTo(3);
  }

  @Test
  void build_firstTransferToRecipient_setsNewRecipientFlag() {
    stubHistory(0, 0, null, false);

    FraudFeatures features = builder.build(
        request("50.00"), sender("100.00", NOW.minus(30, ChronoUnit.DAYS)), recipient("0"), NOW);

    assertThat(features.isNewRecipient()).isTrue();
  }

  @Test
  void build_noThirtyDayHistory_sendsNullAverage() {
    stubHistory(0, 0, null, true);

    FraudFeatures features = builder.build(
        request("50.00"), sender("100.00", NOW.minus(30, ChronoUnit.DAYS)), recipient("0"), NOW);

    assertThat(features.avgAmountLast30d()).isNull();
  }

  @Test
  void build_zeroThirtyDayAverage_isPassedThrough() {
    stubHistory(1, 1, BigDecimal.ZERO, true);

    FraudFeatures features = builder.build(
        request("50.00"), sender("100.00", NOW.minus(30, ChronoUnit.DAYS)), recipient("0"), NOW);

    assertThat(features.avgAmountLast30d()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void build_zeroSenderBalance_doesNotFail() {
    stubHistory(0, 0, null, true);

    FraudFeatures features = builder.build(
        request("50.00"), sender("0", NOW.minus(30, ChronoUnit.DAYS)), recipient("0"), NOW);

    assertThat(features.senderBalance()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(features.amount()).isEqualByComparingTo("50.00");
    assertThat(features.recipientBalance()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void build_accountAgeIsWholeDays() {
    stubHistory(0, 0, null, true);
    Instant createdAt = NOW.minus(9, ChronoUnit.DAYS).minus(23, ChronoUnit.HOURS);

    FraudFeatures features = builder.build(
        request("10.00"), sender("100.00", createdAt), recipient("0"), NOW);

    assertThat(features.senderAccountAgeDays()).isEqualTo(9);
  }

  @Test
  void build_accountCreatedInFuture_clampsAgeToZero() {
    stubHistory(0, 0, null, true);

    FraudFeatures features = builder.build(
        request("10.00"), sender("100.00", NOW.plus(1, ChronoUnit.DAYS)), recipient("0"), NOW);

    assertThat(features.senderAccountAgeDays()).isZero();
  }

  @Test
  void build_hourAndDayOfWeekUseTunisTimeZone() {
    Instant lateUtcNight = Instant.parse("2026-01-15T23:30:00Z");
    stubHistory(lateUtcNight, 0, 0, null, true);

    FraudFeatures features = builder.build(
        request("10.00"),
        sender("100.00", lateUtcNight.minus(10, ChronoUnit.DAYS)),
        recipient("0"),
        lateUtcNight);

    // 23:30 UTC is 00:30 on the next day in Africa/Tunis (UTC+1).
    assertThat(features.hourOfDay()).isZero();
    assertThat(features.dayOfWeek()).isEqualTo(1);
  }

  @Test
  void build_usesTheRequestAccountIdsForHistoryLookups() {
    stubHistory(2, 1, new BigDecimal("20.00"), true);

    FraudFeatures features = builder.build(
        request("30.00"), sender("100.00", NOW.minus(30, ChronoUnit.DAYS)), recipient("0"), NOW);

    verify(transactionRepository).existsBySenderIDAndRecipientID(eq(SENDER_ID), eq(RECIPIENT_ID));
    assertThat(features.senderAccountId()).isEqualTo(SENDER_ID);
    assertThat(features.recipientAccountId()).isEqualTo(RECIPIENT_ID);
  }
}
