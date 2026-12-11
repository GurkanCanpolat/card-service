package com.gurkan.card_service.idempotency.service;

import com.gurkan.card_service.idempotency.exception.IdempotencyConflictException;
import com.gurkan.card_service.idempotency.exception.IdempotencyRequestInProgressException;
import com.gurkan.card_service.idempotency.model.IdempotencyOperation;
import com.gurkan.card_service.idempotency.model.IdempotencyRecord;
import com.gurkan.card_service.idempotency.repository.IdempotencyRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class IdempotencyService {
    private final IdempotencyRecordRepository idempotencyRecordRepository;


    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<StoredIdempotencyResponse> reserveOrGetStoredResponse(
            String idempotencyKey,
            IdempotencyOperation operation,
            String requestHash
    ) {
        Optional<IdempotencyRecord> existingRecord =
                idempotencyRecordRepository.findByIdempotencyKeyAndOperation(
                        idempotencyKey,
                        operation
                );

        if (existingRecord.isPresent()) {
            IdempotencyRecord record = existingRecord.get();

            if (!record.hasSameRequestHash(requestHash)) {
                throw new IdempotencyConflictException(
                        "Idempotency-Key was already used with a different request payload"
                );
            }

            if (record.isCompleted()) {
                return Optional.of(
                        new StoredIdempotencyResponse(
                                record.getResponseStatus(),
                                record.getResponseBody()
                        )
                );
            }

            if (record.isProcessing()) {
                throw new IdempotencyRequestInProgressException(
                        "Request with the same Idempotency-Key is still being processed"
                );
            }

            throw new IdempotencyConflictException(
                    "Idempotency-Key was already used for a failed request"
            );
        }

        IdempotencyRecord newRecord =
                IdempotencyRecord.processing(
                        idempotencyKey,
                        operation,
                        requestHash
                );

        try {
            idempotencyRecordRepository.saveAndFlush(newRecord);
        } catch (DataIntegrityViolationException exception) {
            throw new IdempotencyRequestInProgressException(
                    "Request with the same Idempotency-Key is being processed"
            );
        }

        return Optional.empty();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(
            String idempotencyKey,
            IdempotencyOperation operation,
            int responseStatus,
            String responseBody
    ) {
        IdempotencyRecord record =
                idempotencyRecordRepository.findByIdempotencyKeyAndOperation(
                                idempotencyKey,
                                operation
                        )
                        .orElseThrow(() -> new IllegalStateException(
                                "Idempotency record not found while completing request"
                        ));

        record.complete(responseStatus, responseBody);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(
            String idempotencyKey,
            IdempotencyOperation operation
    ) {
        idempotencyRecordRepository.findByIdempotencyKeyAndOperation(
                        idempotencyKey,
                        operation
                )
                .ifPresent(IdempotencyRecord::fail);
    }
}
