package com.bank.app.transaction.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import com.bank.app.transaction.entity.Transaction;
import com.bank.app.transaction.enums.TransactionStatus;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
class TransactionRepositoryAdminFiltersTest {

  @Autowired
  private TransactionRepository transactionRepository;

  @Autowired
  private TestEntityManager entityManager;

  private UUID senderId;
  private UUID recipientId;
  private UUID otherAccountId;

  @BeforeEach
  void setUp() {
    senderId = UUID.randomUUID();
    recipientId = UUID.randomUUID();
    otherAccountId = UUID.randomUUID();
  }

  private Transaction persistTransfer(UUID sender, UUID recipient, TransactionStatus status) {
    var transaction = new Transaction();
    transaction.setSenderID(sender);
    transaction.setRecipientID(recipient);
    transaction.setAmount(new BigDecimal("10.00"));
    transaction.setTransactionStatus(status);
    entityManager.persist(transaction);
    entityManager.flush();
    return transaction;
  }

  @Test
  void search_noFilters_returnsAllTransfers() {
    persistTransfer(senderId, recipientId, TransactionStatus.COMPLETED);
    persistTransfer(otherAccountId, senderId, TransactionStatus.FRAUD_BLOCKED);
    persistTransfer(UUID.randomUUID(), UUID.randomUUID(), TransactionStatus.PENDING);

    Page<Transaction> page = transactionRepository.search(null, null, PageRequest.of(0, 10));

    assertThat(page.getTotalElements()).isEqualTo(3);
  }

  @Test
  void search_byAccountId_matchesSenderOrRecipient() {
    var sent = persistTransfer(senderId, UUID.randomUUID(), TransactionStatus.COMPLETED);
    var received = persistTransfer(UUID.randomUUID(), senderId, TransactionStatus.PENDING);
    persistTransfer(otherAccountId, UUID.randomUUID(), TransactionStatus.FAILED);

    Page<Transaction> page = transactionRepository.search(senderId, null, PageRequest.of(0, 10));

    assertThat(page.getContent())
        .extracting(Transaction::getId)
        .containsExactlyInAnyOrder(sent.getId(), received.getId());
  }

  @Test
  void search_byStatus_filtersTransfers() {
    persistTransfer(senderId, recipientId, TransactionStatus.PENDING);
    var blocked = persistTransfer(senderId, recipientId, TransactionStatus.FRAUD_BLOCKED);
    persistTransfer(otherAccountId, recipientId, TransactionStatus.COMPLETED);

    Page<Transaction> page = transactionRepository.search(
        null, TransactionStatus.FRAUD_BLOCKED, PageRequest.of(0, 10));

    assertThat(page.getContent())
        .extracting(Transaction::getId)
        .containsExactly(blocked.getId());
  }

  @Test
  void search_byAccountAndStatus_combinesFilters() {
    var matching = persistTransfer(senderId, recipientId, TransactionStatus.FRAUD_BLOCKED);
    persistTransfer(senderId, recipientId, TransactionStatus.COMPLETED);
    persistTransfer(otherAccountId, recipientId, TransactionStatus.FRAUD_BLOCKED);

    Page<Transaction> page = transactionRepository.search(
        senderId, TransactionStatus.FRAUD_BLOCKED, PageRequest.of(0, 10));

    assertThat(page.getContent())
        .extracting(Transaction::getId)
        .containsExactly(matching.getId());
  }

  @Test
  void search_sortedByCreatedAtDescending_returnsNewestFirst() {
    var oldest = persistTransfer(senderId, recipientId, TransactionStatus.COMPLETED);
    var newest = persistTransfer(senderId, recipientId, TransactionStatus.PENDING);
    pinCreatedAt(oldest, Instant.parse("2026-03-04T10:00:00Z"));
    pinCreatedAt(newest, Instant.parse("2026-03-04T11:00:00Z"));

    Page<Transaction> page = transactionRepository.search(
        senderId, null, PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")));

    assertThat(page.getContent()).hasSize(2);
    assertThat(page.getContent().get(0).getId()).isEqualTo(newest.getId());
    assertThat(page.getContent().get(1).getId()).isEqualTo(oldest.getId());
  }

  private void pinCreatedAt(Transaction transaction, Instant createdAt) {
    entityManager.getEntityManager()
        .createQuery("update Transaction t set t.createdAt = :createdAt where t.id = :id")
        .setParameter("createdAt", createdAt)
        .setParameter("id", transaction.getId())
        .executeUpdate();
    entityManager.clear();
  }
}
