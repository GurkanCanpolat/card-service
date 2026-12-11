package com.gurkan.card_service.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gurkan.card_service.dto.CreateTransactionRequest;
import com.gurkan.card_service.dto.TransactionResponse;
import com.gurkan.card_service.idempotency.model.IdempotencyOperation;
import com.gurkan.card_service.idempotency.service.IdempotencyRequestHashService;
import com.gurkan.card_service.idempotency.service.IdempotencyService;
import com.gurkan.card_service.idempotency.service.StoredIdempotencyResponse;
import com.gurkan.card_service.service.CardTransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/transactions")
public class CardTransactionController {
    private final CardTransactionService transactionService;
    private final IdempotencyRequestHashService idempotencyRequestHashService;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    @PostMapping
    @Transactional
    public ResponseEntity<String> createTransaction(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateTransactionRequest request
    ) {
        if (idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Idempotency-Key must contain between 1 and 128 characters"
            );
        }

        String requestHash = idempotencyRequestHashService.hash(request);
        return idempotencyService.reserveOrGetStoredResponse(
                idempotencyKey,
                IdempotencyOperation.CREATE_TRANSACTION,
                requestHash
        ).map(this::toResponseEntity)
                .orElseGet(() -> createAndStoreTransactionResponse(
                        idempotencyKey,
                        request
                ));
    }
    private ResponseEntity<String> toResponseEntity(
            StoredIdempotencyResponse storedResponse
    ) {
        return ResponseEntity
                .status(storedResponse.statusCode())
                .contentType(MediaType.APPLICATION_JSON)
                .body(storedResponse.body());
    }
    private ResponseEntity<String> createAndStoreTransactionResponse(
            String idempotencyKey,
            CreateTransactionRequest request
    ) {
        try {
            TransactionResponse response =
                    transactionService.createTransaction(request);

            String responseBody = objectMapper.writeValueAsString(response);

            idempotencyService.complete(
                    idempotencyKey,
                    IdempotencyOperation.CREATE_TRANSACTION,
                    HttpStatus.CREATED.value(),
                    responseBody
            );

            return ResponseEntity
                    .status(HttpStatus.CREATED)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(responseBody);

        } catch (JsonProcessingException exception) {
            idempotencyService.fail(
                    idempotencyKey,
                    IdempotencyOperation.CREATE_TRANSACTION
            );

            throw new IllegalStateException(
                    "Failed to serialize transaction response",
                    exception
            );

        } catch (RuntimeException exception) {
            idempotencyService.fail(
                    idempotencyKey,
                    IdempotencyOperation.CREATE_TRANSACTION
            );

            throw exception;
        }
    }

    @GetMapping("/card/{cardId}")
    public List<TransactionResponse> getTransactionsByCardId(
            @PathVariable UUID cardId
    ) {
        return transactionService.getTransactionsByCardId(cardId);
    }

    @PostMapping("/{transactionId}/reverse")
    public TransactionResponse reverseTransaction(
            @PathVariable UUID transactionId
    ) {
        return transactionService.reverseTransaction(transactionId);
    }
}
