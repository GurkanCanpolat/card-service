package com.gurkan.card_service.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gurkan.card_service.dto.TransactionCreatedEvent;
import com.gurkan.card_service.enums.TransactionStatus;
import com.gurkan.card_service.enums.TransactionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransactionEventConsumerTest {
    @Test
    void shouldConsumeAmountUsedByTheDevelopmentFailureSimulation() throws Exception {
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        String payload = "{}";
        TransactionCreatedEvent event = new TransactionCreatedEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                BigDecimal.valueOf(9999),
                "TRY",
                TransactionType.PURCHASE,
                TransactionStatus.APPROVED,
                Instant.now()
        );
        when(objectMapper.readValue(eq(payload), eq(TransactionCreatedEvent.class)))
                .thenReturn(event);

        TransactionEventConsumer consumer = new TransactionEventConsumer(objectMapper, false);

        assertDoesNotThrow(() -> consumer.consume(payload));
        verify(objectMapper).readValue(payload, TransactionCreatedEvent.class);
    }
}
