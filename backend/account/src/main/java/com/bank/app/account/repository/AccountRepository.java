package com.bank.app.account.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bank.app.account.entity.Account;
import com.bank.app.account.enums.AccountStatus;

import jakarta.persistence.LockModeType;

public interface AccountRepository extends JpaRepository<Account, UUID> {
  List<Account> findAllByUserId(UUID userId);

  Optional<Account> findByCardNumber(String cardNumber);

  Optional<Account> findByIdAndUserId(UUID id, UUID userId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT a FROM Account a WHERE a.id = :id")
  Optional<Account> findByIdWithLocking(@Param("id") UUID id);

  @Query("""
      SELECT a FROM Account a
      WHERE (:status IS NULL OR a.status = :status)
        AND (:nameQuery IS NULL
          OR LOWER(a.name) LIKE LOWER(CONCAT('%', :nameQuery, '%'))
          OR (:cardQuery IS NOT NULL AND a.cardNumber LIKE CONCAT('%', :cardQuery, '%')))
      """)
  Page<Account> search(@Param("status") AccountStatus status,
      @Param("nameQuery") String nameQuery,
      @Param("cardQuery") String cardQuery,
      Pageable pageable);
}
