package com.gurkan.card_service.idempotency;

import com.gurkan.card_service.idempotency.exception.IdempotencyRequestInProgressException;
import com.gurkan.card_service.idempotency.exception.IdempotencyConflictException;
import com.gurkan.card_service.idempotency.model.IdempotencyOperation;
import com.gurkan.card_service.idempotency.model.IdempotencyRecord;
import com.gurkan.card_service.idempotency.repository.IdempotencyRecordRepository;
import com.gurkan.card_service.idempotency.service.IdempotencyService;
import com.gurkan.card_service.idempotency.service.StoredIdempotencyResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {
    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @InjectMocks
    private IdempotencyService idempotencyService;

    @Test
    void shouldReturnSavedResponseForCompletedRequest() {
        IdempotencyRecord record = IdempotencyRecord.processing(
                "key-1",
                IdempotencyOperation.CREATE_TRANSACTION,
                "request-hash"
        );
        record.complete(201, "{\"id\":\"transaction-1\"}");
        when(idempotencyRecordRepository.findByIdempotencyKeyAndOperation(
                "key-1",
                IdempotencyOperation.CREATE_TRANSACTION
        )).thenReturn(Optional.of(record));

        Optional<StoredIdempotencyResponse> response =
                idempotencyService.reserveOrGetStoredResponse(
                        "key-1",
                        IdempotencyOperation.CREATE_TRANSACTION,
                        "request-hash"
                );

        assertThat(response).contains(new StoredIdempotencyResponse(
                201,
                "{\"id\":\"transaction-1\"}"
        ));
    }

    @Test
    void shouldReportConcurrentReservationAsInProgress() {
        when(idempotencyRecordRepository.findByIdempotencyKeyAndOperation(
                "key-1",
                IdempotencyOperation.CREATE_TRANSACTION
        )).thenReturn(Optional.empty());
        when(idempotencyRecordRepository.saveAndFlush(any(IdempotencyRecord.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> idempotencyService.reserveOrGetStoredResponse(
                "key-1",
                IdempotencyOperation.CREATE_TRANSACTION,
                "request-hash"
        )).isInstanceOf(IdempotencyRequestInProgressException.class);
    }

    @Test
    void shouldRejectReusingKeyWithDifferentRequest() {
        IdempotencyRecord record = IdempotencyRecord.processing(
                "key-1",
                IdempotencyOperation.CREATE_TRANSACTION,
                "original-hash"
        );
        when(idempotencyRecordRepository.findByIdempotencyKeyAndOperation(
                "key-1",
                IdempotencyOperation.CREATE_TRANSACTION
        )).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> idempotencyService.reserveOrGetStoredResponse(
                "key-1",
                IdempotencyOperation.CREATE_TRANSACTION,
                "different-hash"
        )).isInstanceOf(IdempotencyConflictException.class);
    }
}
