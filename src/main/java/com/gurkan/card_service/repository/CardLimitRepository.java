package com.gurkan.card_service.repository;

import com.gurkan.card_service.entity.CardLimit;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CardLimitRepository extends JpaRepository<CardLimit, UUID> {
    Optional<CardLimit> findByCardId(UUID cardId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select cardLimit from CardLimit cardLimit where cardLimit.cardId = :cardId")
    Optional<CardLimit> findByCardIdForUpdate(@Param("cardId") UUID cardId);
}
