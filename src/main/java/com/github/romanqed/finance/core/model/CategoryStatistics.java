package com.github.romanqed.finance.core.model;

import java.math.BigDecimal;

public record CategoryStatistics(Category category, BigDecimal total) {
    public BigDecimal remaining() {
        var budget = category.budget();
        return budget == null ? null : budget.subtract(total);
    }
}
