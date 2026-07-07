package com.bank.app.account.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.bank.app.account.entity.CashOperation;

public interface CashOperationRepository extends JpaRepository<CashOperation, UUID> {

  Optional<CashOperation> findByIdempotencyKey(String idempotencyKey);

  Page<CashOperation> findByAccountId(UUID accountId, Pageable pageable);
}
