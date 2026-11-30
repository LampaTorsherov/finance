package com.github.romanqed.finance.core.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Transaction(UUID id, UUID category, BigDecimal amount, Instant createdAt) {
}
