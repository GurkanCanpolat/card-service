package com.gurkan.card_service.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(
        name = "card_limits",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_card_limits_card_id",
                columnNames = "card_id"
        )
)
public class CardLimit {
    @Id
    private UUID id;

    private UUID cardId;

    private BigDecimal totalLimit;

    private BigDecimal availableLimit;

    private Instant createdAt;

    private Instant updatedAt;
}
