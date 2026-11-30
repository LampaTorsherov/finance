package com.github.romanqed.finance.infra;

import com.github.romanqed.finance.core.model.CategoryStatistics;
import com.github.romanqed.finance.core.service.EventListener;

import java.math.BigDecimal;
import java.util.Objects;

public final class ConsoleEventListener implements EventListener {

    @Override
    public void onBudgetWarning(String owner, CategoryStatistics statistics) {
        System.out.printf(
                "[WARNING] %s: category '%s' has reached at least 80%% of its budget. " +
                        "Spent: %s, budget: %s, remaining: %s.%n",
                owner,
                statistics.category().name(),
                statistics.total().toPlainString(),
                statistics.category().budget().toPlainString(),
                Objects.requireNonNullElse(statistics.remaining(), BigDecimal.ZERO).toPlainString()
        );
    }

    @Override
    public void onBudgetExceeded(String owner, CategoryStatistics statistics) {
        System.out.printf(
                "[WARNING] %s: budget for category '%s' exceeded by %s.%n",
                owner,
                statistics.category().name(),
                Objects.requireNonNullElse(statistics.remaining(), BigDecimal.ZERO).negate().toPlainString()
        );
    }

    @Override
    public void onOverspending(String owner, BigDecimal balance) {
        System.out.printf(
                "[WARNING] %s: expenses exceed income. Current balance: %s.%n",
                owner,
                balance.toPlainString()
        );
    }

    @Override
    public void onZeroBalance(String owner) {
        System.out.printf("[WARNING] %s: wallet balance is zero.%n", owner);
    }
}
