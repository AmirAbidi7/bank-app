package com.bank.app.transaction.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bank.app.transaction.entity.Transaction;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

}
