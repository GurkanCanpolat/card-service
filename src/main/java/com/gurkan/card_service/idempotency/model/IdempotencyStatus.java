package com.gurkan.card_service.idempotency.model;

public enum IdempotencyStatus {
    PROCESSING,
    COMPLETED,
    FAILED
}
