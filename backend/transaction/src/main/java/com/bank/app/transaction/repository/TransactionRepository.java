package com.bank.app.transaction.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bank.app.transaction.entity.Transaction;
import com.bank.app.transaction.enums.TransactionStatus;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

  Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

  Page<Transaction> findBySenderIDOrRecipientIDOrderByCreatedAtDesc(UUID senderId, UUID recipientId, Pageable pageable);

  long countBySenderIDAndCreatedAtGreaterThanEqualAndTransactionStatusNot(
      UUID senderId, Instant since, TransactionStatus excludedStatus);

  @Query("""
      select count(distinct t.recipientID)
      from Transaction t
      where t.senderID = :senderId
        and t.createdAt >= :since
        and t.transactionStatus <> :excludedStatus
      """)
  long countDistinctRecipientsBySenderIdSince(
      @Param("senderId") UUID senderId,
      @Param("since") Instant since,
      @Param("excludedStatus") TransactionStatus excludedStatus);

  @Query("""
      select avg(t.amount)
      from Transaction t
      where t.senderID = :senderId
        and t.createdAt >= :since
        and t.transactionStatus <> :excludedStatus
      """)
  BigDecimal averageAmountBySenderIdSince(
      @Param("senderId") UUID senderId,
      @Param("since") Instant since,
      @Param("excludedStatus") TransactionStatus excludedStatus);

  boolean existsBySenderIDAndRecipientID(UUID senderId, UUID recipientId);

  @Query("""
      select t
      from Transaction t
      where (:accountId is null or t.senderID = :accountId or t.recipientID = :accountId)
        and (:status is null or t.transactionStatus = :status)
      """)
  Page<Transaction> search(
      @Param("accountId") UUID accountId,
      @Param("status") TransactionStatus status,
      Pageable pageable);
}
