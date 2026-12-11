package com.gurkan.card_service.exception;

import com.gurkan.card_service.enums.TransactionType;

public class InvalidTransactionTypeException extends RuntimeException {
    public InvalidTransactionTypeException(TransactionType type) {
        super("Transaction type is not supported by this endpoint: " + type);
    }
}
