package com.gurkan.card_service.exception;

import java.util.UUID;

public class TransactionRequestConflictException extends RuntimeException {
    public TransactionRequestConflictException(UUID requestId) {
        super("Request ID was already used with a different transaction: " + requestId);
    }
}
