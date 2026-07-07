package com.bank.app.notification.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bank.app.notification.entity.ProcessedEvent;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
}
