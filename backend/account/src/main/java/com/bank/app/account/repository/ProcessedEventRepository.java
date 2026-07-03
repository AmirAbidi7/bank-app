package com.bank.app.account.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bank.app.account.entity.ProcessedEvent;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {

}
