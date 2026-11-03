package com.bank.app.notification.config;

import java.util.HashMap;
import java.util.Map;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.util.backoff.FixedBackOff;

import lombok.extern.slf4j.Slf4j;

@Configuration
@Slf4j
public class KafkaConsumerConfig {

  @Value("${spring.kafka.bootstrap-servers:localhost:9092}")
  private String bootstrapServers;

  @Bean
  public ConsumerFactory<String, Object> consumerFactory() {
    Map<String, Object> config = new HashMap<>();
    config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
    config.put(ConsumerConfig.GROUP_ID_CONFIG, "notification-service-group");
    config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
    config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JacksonJsonDeserializer.class);
    config.put("spring.json.trusted.packages", "*");
    config.put("spring.json.type.mapping",
        "com.bank.app.account.event.CashDepositedEvent:com.bank.app.notification.event.CashDepositedEvent,"
        + "com.bank.app.account.event.CashWithdrawnEvent:com.bank.app.notification.event.CashWithdrawnEvent,"
        + "com.bank.app.transaction.event.TransferCompletedEvent:com.bank.app.notification.event.TransferCompletedEvent,"
        + "com.bank.app.transaction.event.TransferFailedEvent:com.bank.app.notification.event.TransferFailedEvent,"
        + "com.bank.app.transaction.event.TransferBlockedEvent:com.bank.app.notification.event.TransferBlockedEvent");
    config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    return new DefaultKafkaConsumerFactory<>(config);
  }

  @Bean
  public DefaultErrorHandler errorHandler() {
    var errorHandler = new DefaultErrorHandler(
        (record, ex) -> log.error("Failed to process record", ex),
        new FixedBackOff(1000L, 3));
    errorHandler.addNotRetryableExceptions(IllegalArgumentException.class, IllegalStateException.class);
    return errorHandler;
  }

  @Bean
  public ConcurrentKafkaListenerContainerFactory<String, Object> kafkaListenerContainerFactory(
      DefaultErrorHandler errorHandler) {
    var factory = new ConcurrentKafkaListenerContainerFactory<String, Object>();
    factory.setConsumerFactory(consumerFactory());
    factory.setCommonErrorHandler(errorHandler);
    return factory;
  }
}
