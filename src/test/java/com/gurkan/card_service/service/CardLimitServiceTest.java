package com.gurkan.card_service.service;

import com.gurkan.card_service.dto.CardLimitResponse;
import com.gurkan.card_service.dto.UpdateCardLimitRequest;
import com.gurkan.card_service.entity.Card;
import com.gurkan.card_service.entity.CardLimit;
import com.gurkan.card_service.mapper.CardLimitMapper;
import com.gurkan.card_service.repository.CardLimitRepository;
import com.gurkan.card_service.repository.CardRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CardLimitServiceTest {
    @Mock
    private CardLimitRepository cardLimitRepository;

    @Mock
    private CardRepository cardRepository;

    @Mock
    private CardLimitMapper cardLimitMapper;

    @InjectMocks
    private CardLimitService cardLimitService;

    @Test
    void shouldPreserveSpentAmountWhenIncreasingCardLimit() {
        UUID cardId = UUID.randomUUID();
        Card card = Card.builder().id(cardId).build();
        CardLimit cardLimit = CardLimit.builder()
                .cardId(cardId)
                .totalLimit(BigDecimal.valueOf(500))
                .availableLimit(BigDecimal.valueOf(300))
                .build();
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));
        when(cardLimitRepository.findByCardIdForUpdate(cardId))
                .thenReturn(Optional.of(cardLimit));
        when(cardLimitRepository.save(any(CardLimit.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(cardLimitMapper.toResponse(any(CardLimit.class)))
                .thenAnswer(invocation -> {
                    CardLimit updated = invocation.getArgument(0);
                    return new CardLimitResponse(
                            updated.getCardId(),
                            updated.getTotalLimit(),
                            updated.getAvailableLimit(),
                            updated.getUpdatedAt()
                    );
                });

        CardLimitResponse response = cardLimitService.updateCardLimit(
                cardId,
                new UpdateCardLimitRequest(BigDecimal.valueOf(600))
        );

        assertThat(response.totalLimit()).isEqualByComparingTo(BigDecimal.valueOf(600));
        assertThat(response.availableLimit()).isEqualByComparingTo(BigDecimal.valueOf(400));
    }

    @Test
    void shouldNotMakeAvailableLimitNegativeWhenLoweringBelowSpentAmount() {
        UUID cardId = UUID.randomUUID();
        Card card = Card.builder().id(cardId).build();
        CardLimit cardLimit = CardLimit.builder()
                .cardId(cardId)
                .totalLimit(BigDecimal.valueOf(500))
                .availableLimit(BigDecimal.valueOf(300))
                .build();
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));
        when(cardLimitRepository.findByCardIdForUpdate(cardId))
                .thenReturn(Optional.of(cardLimit));
        when(cardLimitRepository.save(any(CardLimit.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(cardLimitMapper.toResponse(any(CardLimit.class)))
                .thenAnswer(invocation -> {
                    CardLimit updated = invocation.getArgument(0);
                    return new CardLimitResponse(
                            updated.getCardId(),
                            updated.getTotalLimit(),
                            updated.getAvailableLimit(),
                            updated.getUpdatedAt()
                    );
                });

        CardLimitResponse response = cardLimitService.updateCardLimit(
                cardId,
                new UpdateCardLimitRequest(BigDecimal.valueOf(100))
        );

        assertThat(response.availableLimit()).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
