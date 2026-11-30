package com.github.romanqed.finance;

import com.github.romanqed.finance.core.model.*;
import com.github.romanqed.finance.core.service.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class TestSupport {
    static final Instant NOW = Instant.parse("2026-01-02T03:04:05Z");
    static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    static final String ALICE = "alice";
    static final String BOB = "bob";

    static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }

    static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, money(expected).compareTo(actual));
    }

    static final class MemoryStore<T> implements Store<T> {
        final Map<String, T> table = new HashMap<>();
        int reads;

        @Override
        public T get(String key) {
            ++this.reads;
            return this.table.get(key);
        }

        @Override
        public void put(String key, T value) {
            this.table.put(key, value);
        }
    }

    static final class TestHasher implements PasswordHasher {
        @Override
        public String hash(String password) {
            return "test:" + password;
        }

        @Override
        public boolean verify(String password, String hash) {
            return this.hash(password).equals(hash);
        }
    }

    record Event(String type, String owner, Object value) {
    }

    static final class Events implements com.github.romanqed.finance.core.service.EventListener {
        final List<Event> items = new ArrayList<>();

        @Override
        public void onBudgetWarning(String owner, CategoryStatistics stats) {
            this.items.add(new Event("warning", owner, stats));
        }

        @Override
        public void onBudgetExceeded(String owner, CategoryStatistics stats) {
            this.items.add(new Event("exceeded", owner, stats));
        }

        @Override
        public void onOverspending(String owner, BigDecimal balance) {
            this.items.add(new Event("overspending", owner, balance));
        }

        @Override
        public void onZeroBalance(String owner) {
            this.items.add(new Event("zero", owner, null));
        }
    }

    static final class Fixture {
        final MemoryStore<User> userStore = new MemoryStore<>();
        final MemoryStore<Wallet> walletStore = new MemoryStore<>();
        final StoredUserService users = new StoredUserService(CLOCK, this.userStore, new TestHasher());
        final StoredStatisticsService statistics = new StoredStatisticsService(this.walletStore);
        final Events events = new Events();
        final StoredWalletService wallets = new StoredWalletService(CLOCK, this.walletStore, this.users,
                this.statistics, this.events);

        Fixture() {
            this.users.register(ALICE, "secret");
            this.users.register(BOB, "secret");
        }

        Category category(String name, Direction direction) {
            return this.wallets.createCategory(ALICE, name, direction);
        }

        Transaction add(Category category, String amount) {
            return this.wallets.addTransaction(ALICE, category.id(), money(amount));
        }
    }
}
