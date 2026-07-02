package com.bank.app.account.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bank.app.account.entity.Account;

public interface AccountRepository extends JpaRepository<Account, UUID> {

}
