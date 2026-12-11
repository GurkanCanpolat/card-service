package com.gurkan.card_service.idempotency.repository;

import com.gurkan.card_service.idempotency.model.IdempotencyOperation;
import com.gurkan.card_service.idempotency.model.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {

    Optional<IdempotencyRecord>
    findByIdempotencyKeyAndOperation(
            String idempotencyKey,
            IdempotencyOperation operation
    );
}
