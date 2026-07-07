package com.bank.app.transaction.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProcessedEvent {

  @Id
  private String key;

  @CreationTimestamp
  private Instant processedAt;

  public ProcessedEvent(String key) {
    this.key = key;
  }

}
