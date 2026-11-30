package com.github.romanqed.finance.core.service;

import com.github.romanqed.finance.core.model.CategoryStatistics;
import com.github.romanqed.finance.core.model.Direction;
import com.github.romanqed.finance.core.model.Wallet;
import com.github.romanqed.finance.core.model.WalletStatistics;

import java.math.BigDecimal;
import java.util.*;

public final class StoredStatisticsService implements StatisticsService {
    private final Store<Wallet> store;

    public StoredStatisticsService(Store<Wallet> store) {
        this.store = store;
    }

    private static WalletStatistics calculate(Wallet wallet, Set<UUID> categories) {
        var totals = new HashMap<UUID, BigDecimal>();
        for (var id : categories) {
            if (!wallet.categories().containsKey(id)) {
                throw new IllegalArgumentException("Unknown category: " + id);
            }
            totals.put(id, BigDecimal.ZERO);
        }
        for (var transaction : wallet.transactions()) {
            if (totals.containsKey(transaction.category())) {
                totals.merge(transaction.category(), transaction.amount(), BigDecimal::add);
            }
        }
        var income = BigDecimal.ZERO;
        var expense = BigDecimal.ZERO;
        var statistics = new ArrayList<CategoryStatistics>(totals.size());
        for (var entry : totals.entrySet()) {
            var category = wallet.categories().get(entry.getKey());
            var total = entry.getValue();
            if (category.direction() == Direction.INCOME) {
                income = income.add(total);
            } else {
                expense = expense.add(total);
            }
            statistics.add(new CategoryStatistics(category, total));
        }
        statistics.sort(Comparator.comparing((CategoryStatistics s) -> s.category().direction())
                .thenComparing(s -> s.category().name())
                .thenComparing(s -> s.category().id()));
        return new WalletStatistics(income, expense, List.copyOf(statistics));
    }

    @Override
    public WalletStatistics calculate(String owner) {
        var wallet = this.getWallet(owner);
        return calculate(wallet, wallet.categories().keySet());
    }

    @Override
    public WalletStatistics calculate(String owner, Set<UUID> categories) {
        return calculate(this.getWallet(owner), Objects.requireNonNull(categories));
    }

    private Wallet getWallet(String owner) {
        var wallet = this.store.get(owner);
        return wallet == null ? new Wallet() : wallet;
    }
}
