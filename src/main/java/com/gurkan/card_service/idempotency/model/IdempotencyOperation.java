package com.gurkan.card_service.idempotency.model;

public enum IdempotencyOperation {
    CREATE_CUSTOMER,
    CREATE_CARD,
    CREATE_TRANSACTION,
    REVERSE_TRANSACTION
}
