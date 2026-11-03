package com.bank.app.transaction.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import com.bank.app.transaction.entity.Transaction;
import com.bank.app.transaction.enums.TransactionStatus;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
class TransactionRepositoryFraudQueriesTest {

  private static final Instant NOW = Instant.parse("2026-03-04T10:15:00Z");
  private static final Instant SINCE_24H = NOW.minus(24, ChronoUnit.HOURS);
  private static final Instant SINCE_30D = NOW.minus(30, ChronoUnit.DAYS);

  @Autowired
  private TransactionRepository transactionRepository;

  @Autowired
  private TestEntityManager entityManager;

  private UUID senderId;
  private UUID recipientId;

  @BeforeEach
  void setUp() {
    senderId = UUID.randomUUID();
    recipientId = UUID.randomUUID();
  }

  private void persistTransfer(UUID sender, UUID recipient, String amount,
      TransactionStatus status, Instant createdAt) {
    var transaction = new Transaction();
    transaction.setSenderID(sender);
    transaction.setRecipientID(recipient);
    transaction.setAmount(new BigDecimal(amount));
    transaction.setTransactionStatus(status);
    entityManager.persist(transaction);
    entityManager.flush();

    // @CreationTimestamp owns the insert value, so pin it afterwards.
    entityManager.getEntityManager()
        .createQuery("update Transaction t set t.createdAt = :createdAt where t.id = :id")
        .setParameter("createdAt", createdAt)
        .setParameter("id", transaction.getId())
        .executeUpdate();
    entityManager.clear();
  }

  @Test
  void countInLast24h_countsPriorTransfersExcludingBlockedAndOutsideWindow() {
    persistTransfer(senderId, UUID.randomUUID(), "10.00", TransactionStatus.PENDING, NOW.minus(1, ChronoUnit.HOURS));
    persistTransfer(senderId, UUID.randomUUID(), "10.00", TransactionStatus.COMPLETED, SINCE_24H);
    persistTransfer(senderId, UUID.randomUUID(), "10.00", TransactionStatus.FAILED, NOW.minus(2, ChronoUnit.HOURS));
    persistTransfer(senderId, UUID.randomUUID(), "10.00", TransactionStatus.FRAUD_BLOCKED, NOW.minus(1, ChronoUnit.HOURS));
    persistTransfer(senderId, UUID.randomUUID(), "10.00", TransactionStatus.PENDING, NOW.minus(25, ChronoUnit.HOURS));
    persistTransfer(UUID.randomUUID(), UUID.randomUUID(), "10.00", TransactionStatus.PENDING, NOW.minus(1, ChronoUnit.HOURS));

    long count = transactionRepository
        .countBySenderIDAndCreatedAtGreaterThanEqualAndTransactionStatusNot(
            senderId, SINCE_24H, TransactionStatus.FRAUD_BLOCKED);

    assertThat(count).isEqualTo(3);
  }

  @Test
  void countDistinctRecipientsInLast24h_excludesBlockedDuplicatesAndOutsideWindow() {
    persistTransfer(senderId, recipientId, "10.00", TransactionStatus.PENDING, NOW.minus(1, ChronoUnit.HOURS));
    persistTransfer(senderId, recipientId, "10.00", TransactionStatus.COMPLETED, NOW.minus(3, ChronoUnit.HOURS));
    persistTransfer(senderId, UUID.randomUUID(), "10.00", TransactionStatus.PENDING, NOW.minus(4, ChronoUnit.HOURS));
    persistTransfer(senderId, UUID.randomUUID(), "10.00", TransactionStatus.FRAUD_BLOCKED, NOW.minus(1, ChronoUnit.HOURS));
    persistTransfer(senderId, UUID.randomUUID(), "10.00", TransactionStatus.PENDING, NOW.minus(25, ChronoUnit.HOURS));
    persistTransfer(UUID.randomUUID(), UUID.randomUUID(), "10.00", TransactionStatus.PENDING, NOW.minus(1, ChronoUnit.HOURS));

    long distinctRecipients = transactionRepository
        .countDistinctRecipientsBySenderIdSince(senderId, SINCE_24H, TransactionStatus.FRAUD_BLOCKED);

    assertThat(distinctRecipients).isEqualTo(2);
  }

  @Test
  void averageAmountLast30d_averagesPriorTransfersExcludingBlockedAndOutsideWindow() {
    persistTransfer(senderId, UUID.randomUUID(), "100.00", TransactionStatus.COMPLETED, NOW.minus(10, ChronoUnit.DAYS));
    persistTransfer(senderId, UUID.randomUUID(), "200.00", TransactionStatus.PENDING, NOW.minus(29, ChronoUnit.DAYS));
    persistTransfer(senderId, UUID.randomUUID(), "900.00", TransactionStatus.FRAUD_BLOCKED, NOW.minus(5, ChronoUnit.DAYS));
    persistTransfer(senderId, UUID.randomUUID(), "1000.00", TransactionStatus.COMPLETED, NOW.minus(31, ChronoUnit.DAYS));
    persistTransfer(UUID.randomUUID(), UUID.randomUUID(), "5000.00", TransactionStatus.PENDING, NOW.minus(5, ChronoUnit.DAYS));

    BigDecimal average = transactionRepository
        .averageAmountBySenderIdSince(senderId, SINCE_30D, TransactionStatus.FRAUD_BLOCKED);

    assertThat(average).isEqualByComparingTo("150.00");
  }

  @Test
  void averageAmountLast30d_noHistory_returnsNull() {
    persistTransfer(senderId, UUID.randomUUID(), "100.00", TransactionStatus.FRAUD_BLOCKED, NOW.minus(1, ChronoUnit.DAYS));
    persistTransfer(senderId, UUID.randomUUID(), "100.00", TransactionStatus.COMPLETED, NOW.minus(31, ChronoUnit.DAYS));

    BigDecimal average = transactionRepository
        .averageAmountBySenderIdSince(senderId, SINCE_30D, TransactionStatus.FRAUD_BLOCKED);

    assertThat(average).isNull();
  }

  @Test
  void existsBySenderAndRecipient_isLifetimeAndSenderScoped() {
    persistTransfer(senderId, recipientId, "10.00", TransactionStatus.COMPLETED, NOW.minus(100, ChronoUnit.DAYS));
    persistTransfer(UUID.randomUUID(), recipientId, "10.00", TransactionStatus.COMPLETED, NOW.minus(1, ChronoUnit.DAYS));

    assertThat(transactionRepository.existsBySenderIDAndRecipientID(senderId, recipientId)).isTrue();
    assertThat(transactionRepository.existsBySenderIDAndRecipientID(senderId, UUID.randomUUID())).isFalse();
  }
}
