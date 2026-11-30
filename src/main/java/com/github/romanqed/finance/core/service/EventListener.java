package com.github.romanqed.finance.core.service;

import com.github.romanqed.finance.core.model.CategoryStatistics;

import java.math.BigDecimal;

public interface EventListener {

    void onBudgetWarning(String owner, CategoryStatistics statistics);

    void onBudgetExceeded(String owner, CategoryStatistics statistics);

    void onOverspending(String owner, BigDecimal balance);

    void onZeroBalance(String owner);
}
