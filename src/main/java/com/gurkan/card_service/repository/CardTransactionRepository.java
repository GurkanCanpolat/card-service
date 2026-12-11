package com.gurkan.card_service.repository;

import com.gurkan.card_service.entity.CardTransaction;
import com.gurkan.card_service.enums.TransactionStatus;
import com.gurkan.card_service.enums.TransactionType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CardTransactionRepository extends JpaRepository<CardTransaction, UUID> {
    List<CardTransaction> findByCardId(UUID cardId);
    boolean existsByOriginalTransactionId(UUID originalTransactionId);
    Optional<CardTransaction> findByRequestId(UUID requestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ct from CardTransaction ct where ct.id = :transactionId")
    Optional<CardTransaction> findByIdForUpdate(@Param("transactionId") UUID transactionId);

    @Query("""
            select coalesce(sum(ct.amount), 0)
            from CardTransaction ct
            where ct.cardId = :cardId
              and upper(ct.currency) = 'TRY'
              and ct.createdAt >= :start
              and ct.createdAt < :end
              and ct.status in :statuses
              and ct.type in :types
            """)
    BigDecimal sumDailySpend(
            @Param("cardId") UUID cardId,
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("statuses") List<TransactionStatus> statuses,
            @Param("types") List<TransactionType> types
    );
}
