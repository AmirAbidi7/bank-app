package com.bank.app.notification.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.bank.app.notification.entity.Receipt;
import com.bank.app.notification.enums.NotificationStatus;

public interface ReceiptRepository extends JpaRepository<Receipt, UUID> {

  Page<Receipt> findByAccountId(UUID accountId, Pageable pageable);

  Page<Receipt> findByStatus(NotificationStatus status, Pageable pageable);
}
