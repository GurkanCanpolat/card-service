package com.gurkan.card_service.service;

import com.gurkan.card_service.dto.CreateTransactionRequest;
import com.gurkan.card_service.dto.TransactionResponse;
import com.gurkan.card_service.entity.Card;
import com.gurkan.card_service.entity.Customer;
import com.gurkan.card_service.entity.CardLimit;
import com.gurkan.card_service.entity.CardTransaction;
import com.gurkan.card_service.enums.CardStatus;
import com.gurkan.card_service.enums.CardType;
import com.gurkan.card_service.enums.TransactionStatus;
import com.gurkan.card_service.enums.TransactionType;
import com.gurkan.card_service.exception.InvalidTransactionTypeException;
import com.gurkan.card_service.mapper.CardTransactionMapper;
import com.gurkan.card_service.repository.CardLimitRepository;
import com.gurkan.card_service.repository.CardRepository;
import com.gurkan.card_service.repository.CardTransactionRepository;
import com.gurkan.card_service.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.gurkan.card_service.repository.OutboxEventRepository;
import com.gurkan.card_service.metrics.TransactionMetrics;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@ExtendWith(MockitoExtension.class)
public class CardTransactionServiceTest {
    @Mock
    private CardRepository cardRepository;

    @Mock
    private CardTransactionRepository transactionRepository;

    @Mock
    private CardLimitRepository cardLimitRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private TransactionMetrics transactionMetrics;

    @Mock
    private CardTransactionMapper transactionMapper;

    @InjectMocks
    private CardTransactionService transactionService;

    @Test
    void shouldApproveTransactionAndDecreaseAvailableLimit() throws Exception {
        UUID cardId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();

        Card card = Card.builder()
                .id(cardId)
                .customerId(UUID.randomUUID())
                .cardType(CardType.CREDIT)
                .status(CardStatus.ACTIVE)
                .build();

        Customer customer = Customer.builder()
                .id(card.getCustomerId())
                .fullName("Test User")
                .email("test@example.com")
                .phoneNumber("+900000000000")
                .build();

        CardLimit cardLimit = CardLimit.builder()
                .id(UUID.randomUUID())
                .cardId(cardId)
                .totalLimit(BigDecimal.valueOf(10_000))
                .availableLimit(BigDecimal.valueOf(10_000))
                .build();

        // note: CreateTransactionRequest(record) parameter order is (cardId, requestId, amount, currency, type)
        CreateTransactionRequest request = new CreateTransactionRequest(
                cardId,
                requestId,
                BigDecimal.valueOf(2_500),
                "TRY",
                TransactionType.PURCHASE
        );

        when(transactionRepository.findByRequestId(any(UUID.class)))
                .thenReturn(Optional.empty());

        when(cardRepository.findById(any(UUID.class)))
                .thenReturn(Optional.of(card));

        // returning Optional.of(null) would throw NullPointerException at runtime
        when(customerRepository.findById(any(UUID.class)))
                .thenReturn(Optional.of(customer));

        when(cardLimitRepository.findByCardIdForUpdate(any(UUID.class)))
                .thenReturn(Optional.of(cardLimit));

        when(transactionRepository.sumDailySpend(any(), any(), any(), any(), any()))
                .thenReturn(BigDecimal.ZERO);

        when(transactionRepository.saveAndFlush(any(CardTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(objectMapper.writeValueAsString(any()))
                .thenReturn("{}");

        when(transactionMapper.toResponse(any(CardTransaction.class)))
                .thenAnswer(invocation -> {
                    CardTransaction transaction = invocation.getArgument(0);

                    return new TransactionResponse(
                            transaction.getId(),
                            transaction.getCardId(),
                            transaction.getOriginalTransactionId(),
                            transaction.getAmount(),
                            transaction.getCurrency(),
                            transaction.getType(),
                            transaction.getStatus(),
                            transaction.getCreatedAt()
                    );
                });

        TransactionResponse response =
                transactionService.createTransaction(request);

        assertThat(response.status()).isEqualTo(TransactionStatus.APPROVED);
        assertThat(cardLimit.getAvailableLimit())
                .isEqualByComparingTo(BigDecimal.valueOf(7_500));

        verify(cardRepository).findById(cardId);
        verify(cardLimitRepository).findByCardIdForUpdate(cardId);
        verify(transactionRepository).saveAndFlush(any(CardTransaction.class));
        verify(cardLimitRepository).save(cardLimit);
    }

    @Test
    void shouldApproveTransactionWhenAmountExactlyMatchesAvailableLimit() throws Exception {
        UUID cardId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        BigDecimal amount = BigDecimal.valueOf(2_500);

        Card card = Card.builder()
                .id(cardId)
                .customerId(customerId)
                .cardType(CardType.CREDIT)
                .status(CardStatus.ACTIVE)
                .build();
        Customer customer = Customer.builder()
                .id(customerId)
                .build();
        CardLimit cardLimit = CardLimit.builder()
                .id(UUID.randomUUID())
                .cardId(cardId)
                .totalLimit(amount)
                .availableLimit(amount)
                .build();
        CreateTransactionRequest request = new CreateTransactionRequest(
                cardId,
                requestId,
                amount,
                "TRY",
                TransactionType.PURCHASE
        );

        when(transactionRepository.findByRequestId(requestId)).thenReturn(Optional.empty());
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
        when(cardLimitRepository.findByCardIdForUpdate(cardId)).thenReturn(Optional.of(cardLimit));
        when(transactionRepository.sumDailySpend(any(), any(), any(), any(), any()))
                .thenReturn(BigDecimal.ZERO);
        when(transactionRepository.saveAndFlush(any(CardTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(objectMapper.writeValueAsString(any()))
                .thenReturn("{}");
        when(transactionMapper.toResponse(any(CardTransaction.class)))
                .thenAnswer(invocation -> {
                    CardTransaction transaction = invocation.getArgument(0);
                    return new TransactionResponse(
                            transaction.getId(),
                            transaction.getCardId(),
                            transaction.getOriginalTransactionId(),
                            transaction.getAmount(),
                            transaction.getCurrency(),
                            transaction.getType(),
                            transaction.getStatus(),
                            transaction.getCreatedAt()
                    );
                });

        TransactionResponse response = transactionService.createTransaction(request);

        assertThat(response.status()).isEqualTo(TransactionStatus.APPROVED);
        assertThat(cardLimit.getAvailableLimit()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(transactionRepository).saveAndFlush(argThat(transaction ->
                transaction.getStatus() == TransactionStatus.APPROVED
        ));
    }

    @Test
    void shouldDeclineTransactionThatWouldExceedDailyTryLimit() throws Exception {
        UUID cardId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        BigDecimal amount = BigDecimal.valueOf(1_500);

        Card card = Card.builder()
                .id(cardId)
                .customerId(customerId)
                .cardType(CardType.CREDIT)
                .status(CardStatus.ACTIVE)
                .build();
        CardLimit cardLimit = CardLimit.builder()
                .id(UUID.randomUUID())
                .cardId(cardId)
                .totalLimit(BigDecimal.valueOf(20_000))
                .availableLimit(BigDecimal.valueOf(20_000))
                .build();
        CreateTransactionRequest request = new CreateTransactionRequest(
                cardId,
                requestId,
                amount,
                "TRY",
                TransactionType.PURCHASE
        );

        when(transactionRepository.findByRequestId(requestId)).thenReturn(Optional.empty());
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));
        when(customerRepository.findById(customerId))
                .thenReturn(Optional.of(Customer.builder().id(customerId).build()));
        when(cardLimitRepository.findByCardIdForUpdate(cardId)).thenReturn(Optional.of(cardLimit));
        when(transactionRepository.sumDailySpend(any(), any(), any(), any(), any()))
                .thenReturn(BigDecimal.valueOf(9_000));
        when(transactionRepository.saveAndFlush(any(CardTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        when(transactionMapper.toResponse(any(CardTransaction.class)))
                .thenAnswer(invocation -> {
                    CardTransaction transaction = invocation.getArgument(0);
                    return new TransactionResponse(
                            transaction.getId(),
                            transaction.getCardId(),
                            transaction.getOriginalTransactionId(),
                            transaction.getAmount(),
                            transaction.getCurrency(),
                            transaction.getType(),
                            transaction.getStatus(),
                            transaction.getCreatedAt()
                    );
                });

        TransactionResponse response = transactionService.createTransaction(request);

        assertThat(response.status()).isEqualTo(TransactionStatus.DECLINED);
        assertThat(cardLimit.getAvailableLimit()).isEqualByComparingTo(BigDecimal.valueOf(20_000));
    }

    @Test
    void shouldRejectRefundsFromTransactionCreationEndpoint() {
        CreateTransactionRequest request = new CreateTransactionRequest(
                UUID.randomUUID(),
                UUID.randomUUID(),
                BigDecimal.valueOf(100),
                "TRY",
                TransactionType.REFUND
        );

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> transactionService.createTransaction(request)
        ).isInstanceOf(InvalidTransactionTypeException.class);
    }
}
