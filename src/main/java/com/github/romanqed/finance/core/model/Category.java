package com.github.romanqed.finance.core.model;

import java.math.BigDecimal;
import java.util.UUID;

public record Category(UUID id, String name, Direction direction, BigDecimal budget) {
}
