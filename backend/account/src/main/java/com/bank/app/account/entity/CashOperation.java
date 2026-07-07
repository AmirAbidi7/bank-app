package com.bank.app.account.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import com.bank.app.account.enums.CashOperationStatus;
import com.bank.app.account.enums.CashOperationType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(uniqueConstraints = {
    @UniqueConstraint(columnNames = "idempotencyKey")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CashOperation {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  private UUID accountId;

  @Enumerated(EnumType.STRING)
  private CashOperationType type;

  private BigDecimal amount;

  @Enumerated(EnumType.STRING)
  private CashOperationStatus status;

  private String failureReason;

  @Column(unique = true)
  private String idempotencyKey;

  @CreationTimestamp
  private Instant createdAt;
}
