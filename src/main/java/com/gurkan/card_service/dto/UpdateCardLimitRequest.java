package com.gurkan.card_service.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpdateCardLimitRequest(@NotNull
                                             @DecimalMin(value = "0.00")
                                             @Digits(integer = 17, fraction = 2)
                                     BigDecimal totalLimit) {
}
