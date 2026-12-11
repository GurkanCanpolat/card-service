package com.gurkan.card_service.idempotency.service;

public record StoredIdempotencyResponse(
        int statusCode,
        String body
) {
}