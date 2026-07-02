package com.bank.app.notification.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bank.app.notification.entity.Receipt;

public interface ReceiptRepository extends JpaRepository<Receipt, UUID> {

}
