package com.bank.app.transaction.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bank.app.transaction.entity.ProcessedEvent;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
}
