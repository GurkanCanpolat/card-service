package com.gurkan.card_service.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gurkan.card_service.dto.TransactionCreatedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Slf4j
public class TransactionEventConsumer {
    private final ObjectMapper objectMapper;
    private final boolean simulateFailure;

    public TransactionEventConsumer(
            ObjectMapper objectMapper,
            @Value("${card-service.kafka.consumer.simulate-failure:false}") boolean simulateFailure
    ) {
        this.objectMapper = objectMapper;
        this.simulateFailure = simulateFailure;
    }

    @KafkaListener(
            topics = KafkaTopics.TRANSACTION_EVENTS,
            groupId = "notification-group"
    )
    public void consume(String payload) throws Exception{
        TransactionCreatedEvent event = objectMapper.readValue(
                payload,
                TransactionCreatedEvent.class
        );

        log.info(
                "Transaction consumed. transactionId={}, amount={}",
                event.transactionId(),
                event.amount()
        );
        if (simulateFailure
                && event.amount() != null
                && BigDecimal.valueOf(9999).compareTo(event.amount()) == 0) {
            throw new RuntimeException("Simulated consumer failure");
        }
    }
}
