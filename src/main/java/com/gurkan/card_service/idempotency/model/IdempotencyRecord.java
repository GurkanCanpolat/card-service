package com.gurkan.card_service.idempotency.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "idempotency_record",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_idempotency_key_operation",
                        columnNames = {
                                "idempotency_key",
                                "operation"
                        }
                )
        },
        indexes = {
                @Index(
                        name = "idx_idempotency_record_status",
                        columnList = "status"
                ),
                @Index(
                        name = "idx_idempotency_record_created_at",
                        columnList = "created_at"
                )
        }
)
public class IdempotencyRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(
            name = "idempotency_key",
            nullable = false,
            updatable = false,
            length = 128
    )
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "operation",
            nullable = false,
            updatable = false,
            length = 64
    )
    private IdempotencyOperation operation;

    @Column(
            name = "request_hash",
            nullable = false,
            updatable = false,
            length = 64
    )
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "status",
            nullable = false,
            length = 32
    )
    private IdempotencyStatus status;

    @Column(name = "response_status")
    private Integer responseStatus;

    @Column(
            name = "response_body",
            columnDefinition = "TEXT"
    )
    private String responseBody;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(
            name = "updated_at",
            nullable = false
    )
    private Instant updatedAt;

    @Version
    @Column(name = "version")
    private Long version = 0L;

    protected IdempotencyRecord() {
        // Required by JPA
    }

    private IdempotencyRecord(
            String idempotencyKey,
            IdempotencyOperation operation,
            String requestHash
    ) {
        this.idempotencyKey = Objects.requireNonNull(
                idempotencyKey,
                "idempotencyKey must not be null"
        );
        this.operation = Objects.requireNonNull(
                operation,
                "operation must not be null"
        );
        this.requestHash = Objects.requireNonNull(
                requestHash,
                "requestHash must not be null"
        );
        this.status = IdempotencyStatus.PROCESSING;
    }

    public static IdempotencyRecord processing(
            String idempotencyKey,
            IdempotencyOperation operation,
            String requestHash
    ) {
        return new IdempotencyRecord(
                idempotencyKey,
                operation,
                requestHash
        );
    }

    public void complete(
            int responseStatus,
            String responseBody
    ) {
        this.responseStatus = responseStatus;
        this.responseBody = responseBody;
        this.status = IdempotencyStatus.COMPLETED;
    }

    public void fail() {
        this.status = IdempotencyStatus.FAILED;
    }

    public boolean hasSameRequestHash(String requestHash) {
        return this.requestHash.equals(requestHash);
    }

    public boolean isProcessing() {
        return status == IdempotencyStatus.PROCESSING;
    }

    public boolean isCompleted() {
        return status == IdempotencyStatus.COMPLETED;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.version == null) {
            this.version = 0L;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public IdempotencyOperation getOperation() {
        return operation;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public IdempotencyStatus getStatus() {
        return status;
    }

    public Integer getResponseStatus() {
        return responseStatus;
    }

    public String getResponseBody() {
        return responseBody;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
