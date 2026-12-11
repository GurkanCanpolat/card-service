package com.gurkan.card_service.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gurkan.card_service.dto.CreateTransactionRequest;
import com.gurkan.card_service.dto.TransactionCreatedEvent;
import com.gurkan.card_service.dto.TransactionResponse;
import com.gurkan.card_service.entity.CardLimit;
import com.gurkan.card_service.entity.CardTransaction;
import com.gurkan.card_service.entity.OutboxEvent;
import com.gurkan.card_service.enums.CardStatus;
import com.gurkan.card_service.enums.OutboxEventStatus;
import com.gurkan.card_service.enums.TransactionStatus;
import com.gurkan.card_service.enums.TransactionType;
import com.gurkan.card_service.exception.*;
import com.gurkan.card_service.mapper.CardTransactionMapper;
import com.gurkan.card_service.metrics.TransactionMetrics;
import com.gurkan.card_service.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.ZoneOffset;

@Service
@RequiredArgsConstructor
public class CardTransactionService {
    private final CardRepository cardRepository;
    private final CardTransactionMapper cardTransactionMapper;
    private final CardTransactionRepository cardTransactionRepository;
    private final CustomerRepository customerRepository;
    private final CardLimitRepository cardLimitRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final TransactionMetrics transactionMetrics;

    private static final BigDecimal DAILY_TRANSACTION_LIMIT = BigDecimal.valueOf(10_000);
    private static final List<TransactionStatus> DAILY_LIMIT_STATUSES = List.of(
            TransactionStatus.APPROVED,
            TransactionStatus.PENDING_SETTLEMENT,
            TransactionStatus.SETTLED
    );
    private static final List<TransactionType> DAILY_LIMIT_TYPES = List.of(
            TransactionType.PURCHASE,
            TransactionType.CASH_WITHDRAWAL
    );

    @Transactional
    public TransactionResponse createTransaction(CreateTransactionRequest request) {
        validateTransactionType(request.type());

        Optional<CardTransaction> existingTransaction =
                cardTransactionRepository.findByRequestId(request.requestId());
        if (existingTransaction.isPresent()) {
            return returnExistingOrThrowConflict(existingTransaction.get(), request);
        }

        var card = cardRepository.findById(request.cardId())
                .orElseThrow(() -> new CardNotFoundException(request.cardId()));
        if (card.getStatus() != CardStatus.ACTIVE) {
            throw new CardNotActiveException(card.getId(), card.getStatus());
        }

        customerRepository.findById(card.getCustomerId())
                .orElseThrow(() -> new CustomerNotFoundException(card.getCustomerId()));

        CardLimit cardLimit = cardLimitRepository.findByCardIdForUpdate(card.getId())
                .orElseThrow(() -> new CardLimitNotFoundException(card.getId()));

        existingTransaction = cardTransactionRepository.findByRequestId(request.requestId());
        if (existingTransaction.isPresent()) {
            return returnExistingOrThrowConflict(existingTransaction.get(), request);
        }

        TransactionStatus transactionStatus = determineTransactionStatus(request, cardLimit);

        if (transactionStatus == TransactionStatus.APPROVED) {
            cardLimit.setAvailableLimit(
                    cardLimit.getAvailableLimit().subtract(request.amount())
            );
            cardLimit.setUpdatedAt(Instant.now());
            cardLimitRepository.save(cardLimit);
        }

        CardTransaction transaction = CardTransaction.builder()
                .id(UUID.randomUUID())
                .cardId(request.cardId())
                .amount(request.amount())
                .currency(request.currency())
                .type(request.type())
                .status(transactionStatus)
                .createdAt(Instant.now())
                .requestId(request.requestId())
                .build();
        CardTransaction savedTransaction;
        try {
            savedTransaction = cardTransactionRepository.saveAndFlush(transaction);
        } catch (DataIntegrityViolationException exception) {
            throw new TransactionRequestConflictException(request.requestId());
        }

        createOutboxEvent(savedTransaction, "TRANSACTION_CREATED");
        if (transactionStatus == TransactionStatus.APPROVED) {
            transactionMetrics.recordApproved();
        } else {
            transactionMetrics.recordDeclined();
        }
        return cardTransactionMapper.toResponse(savedTransaction);
    }

    public List<TransactionResponse> getTransactionsByCardId(UUID cardId) {
        cardRepository.findById(cardId)
                .orElseThrow(() -> new CardNotFoundException(cardId));

        return cardTransactionRepository.findByCardId(cardId)
                .stream()
                .map(cardTransactionMapper::toResponse)
                .toList();
    }
    private TransactionStatus determineTransactionStatus(
            CreateTransactionRequest request,
            CardLimit cardLimit
    ) {
        if (request.amount().compareTo(cardLimit.getAvailableLimit()) > 0
                || exceedsDailyLimit(request, cardLimit.getCardId())) {
            return TransactionStatus.DECLINED;
        }

        return TransactionStatus.APPROVED;
    }

    private boolean exceedsDailyLimit(CreateTransactionRequest request, UUID cardId) {
        if (!"TRY".equalsIgnoreCase(request.currency())) {
            return false;
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Instant start = today.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        BigDecimal dailySpend = Optional.ofNullable(
                cardTransactionRepository.sumDailySpend(
                        cardId,
                        start,
                        end,
                        DAILY_LIMIT_STATUSES,
                        DAILY_LIMIT_TYPES
                )
        ).orElse(BigDecimal.ZERO);

        return dailySpend.add(request.amount()).compareTo(DAILY_TRANSACTION_LIMIT) > 0;
    }

    private void validateTransactionType(TransactionType type) {
        if (type != TransactionType.PURCHASE
                && type != TransactionType.CASH_WITHDRAWAL) {
            throw new InvalidTransactionTypeException(type);
        }
    }

    private TransactionResponse returnExistingOrThrowConflict(
            CardTransaction existingTransaction,
            CreateTransactionRequest request
    ) {
        boolean sameRequest = existingTransaction.getCardId().equals(request.cardId())
                && existingTransaction.getAmount().compareTo(request.amount()) == 0
                && existingTransaction.getCurrency().equalsIgnoreCase(request.currency())
                && existingTransaction.getType() == request.type();
        if (!sameRequest) {
            throw new TransactionRequestConflictException(request.requestId());
        }

        return cardTransactionMapper.toResponse(existingTransaction);
    }

    @Transactional
    public TransactionResponse reverseTransaction(UUID transactionId) {
        CardTransaction originalTransaction = cardTransactionRepository.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new InvalidTransactionReversalException(
                        transactionId,
                        "Original transaction not found"
                ));

        validateReversal(originalTransaction);

        CardLimit cardLimit = cardLimitRepository.findByCardIdForUpdate(originalTransaction.getCardId())
                .orElseThrow(() -> new CardLimitNotFoundException(originalTransaction.getCardId()));

        CardTransaction reversalTransaction = CardTransaction.builder()
                .id(UUID.randomUUID())
                .cardId(originalTransaction.getCardId())
                .originalTransactionId(originalTransaction.getId())
                .amount(originalTransaction.getAmount())
                .currency(originalTransaction.getCurrency())
                .type(TransactionType.REVERSAL)
                .status(TransactionStatus.APPROVED)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        originalTransaction.setStatus(TransactionStatus.REVERSED);
        originalTransaction.setUpdatedAt(Instant.now());

        BigDecimal restoredLimit = cardLimit.getAvailableLimit().add(originalTransaction.getAmount());
        cardLimit.setAvailableLimit(restoredLimit.min(cardLimit.getTotalLimit()));
        cardLimit.setUpdatedAt(Instant.now());

        cardTransactionRepository.save(originalTransaction);
        cardLimitRepository.save(cardLimit);

        CardTransaction savedReversalTransaction =
                cardTransactionRepository.saveAndFlush(reversalTransaction);
        createOutboxEvent(savedReversalTransaction, "TRANSACTION_REVERSED");
        transactionMetrics.recordReversed();

        return cardTransactionMapper.toResponse(savedReversalTransaction);
    }

    private void validateReversal(CardTransaction transaction) {
        if (transaction.getStatus() != TransactionStatus.APPROVED) {
            throw new InvalidTransactionReversalException(
                    transaction.getId(),
                    "Only APPROVED transactions can be reversed"
            );
        }

        if (transaction.getType() == TransactionType.REVERSAL) {
            throw new InvalidTransactionReversalException(
                    transaction.getId(),
                    "Reversal transaction cannot be reversed again"
            );
        }

        if (cardTransactionRepository.existsByOriginalTransactionId(transaction.getId())) {
            throw new InvalidTransactionReversalException(
                    transaction.getId(),
                    "Transaction has already been reversed"
            );
        }
    }

    private void createOutboxEvent(CardTransaction transaction, String eventType) {
        TransactionCreatedEvent event = new TransactionCreatedEvent(
                transaction.getId(),
                transaction.getRequestId(),
                transaction.getCardId(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getType(),
                transaction.getStatus(),
                transaction.getCreatedAt()
        );

        try {
            OutboxEvent outboxEvent = OutboxEvent.builder()
                    .id(UUID.randomUUID())
                    .aggregateType("CARD_TRANSACTION")
                    .aggregateId(transaction.getId())
                    .eventType(eventType)
                    .payload(objectMapper.writeValueAsString(event))
                    .status(OutboxEventStatus.PENDING)
                    .createdAt(Instant.now())
                    .build();

            outboxEventRepository.save(outboxEvent);

        } catch (JsonProcessingException exception) {
            throw new RuntimeException("Failed to serialize transaction event", exception);
        }
    }
}
