package com.gurkan.card_service.service;

import com.gurkan.card_service.entity.OutboxEvent;
import com.gurkan.card_service.enums.OutboxEventStatus;
import com.gurkan.card_service.event.EventDispatcher;
import com.gurkan.card_service.event.TransactionEventProducer;
import com.gurkan.card_service.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherServiceTest {
    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private EventDispatcher eventDispatcher;

    @Mock
    private TransactionEventProducer producer;

    @InjectMocks
    private OutboxPublisherService outboxPublisherService;

    @Test
    void shouldRetryFailedPublishAndEventuallyMarkEventFailed() {
        OutboxEvent event = pendingEvent();
        when(outboxEventRepository.findTop10ByStatusOrderByCreatedAtAsc(OutboxEventStatus.PENDING))
                .thenReturn(List.of(event));
        doThrow(new IllegalStateException("Kafka unavailable"))
                .when(producer)
                .publish(anyString(), anyString(), anyString());

        outboxPublisherService.publishPendingEvents();
        assertThat(event.getAttemptCount()).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.PENDING);

        outboxPublisherService.publishPendingEvents();
        assertThat(event.getAttemptCount()).isEqualTo(2);
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.PENDING);

        outboxPublisherService.publishPendingEvents();
        assertThat(event.getAttemptCount()).isEqualTo(3);
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.FAILED);
        verify(eventDispatcher, org.mockito.Mockito.never()).dispatch(any());
    }

    @Test
    void shouldMarkEventPublishedAfterKafkaSendAndDispatch() {
        OutboxEvent event = pendingEvent();
        when(outboxEventRepository.findTop10ByStatusOrderByCreatedAtAsc(OutboxEventStatus.PENDING))
                .thenReturn(List.of(event));

        outboxPublisherService.publishPendingEvents();

        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.PUBLISHED);
        assertThat(event.getPublishedAt()).isNotNull();
        InOrder order = inOrder(producer, eventDispatcher);
        order.verify(producer).publish(anyString(), anyString(), anyString());
        order.verify(eventDispatcher).dispatch(event);
    }

    private OutboxEvent pendingEvent() {
        return OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateType("CARD_TRANSACTION")
                .aggregateId(UUID.randomUUID())
                .eventType("TRANSACTION_CREATED")
                .payload("{}")
                .status(OutboxEventStatus.PENDING)
                .createdAt(Instant.now())
                .build();
    }
}
