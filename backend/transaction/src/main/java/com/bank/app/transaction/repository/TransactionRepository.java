package com.bank.app.transaction.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.bank.app.transaction.entity.Transaction;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

  Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

  Page<Transaction> findBySenderIDOrRecipientIDOrderByCreatedAtDesc(UUID senderId, UUID recipientId, Pageable pageable);
}
