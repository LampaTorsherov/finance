package com.github.romanqed.finance.core.model;

import java.math.BigDecimal;
import java.util.List;

public record WalletStatistics(BigDecimal income, BigDecimal expense, List<CategoryStatistics> categories) {
    public BigDecimal balance() {
        return income.subtract(expense);
    }
}
