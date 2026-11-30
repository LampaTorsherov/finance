package com.github.romanqed.finance;

import com.github.romanqed.finance.core.model.CategoryStatistics;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.github.romanqed.finance.TestSupport.*;
import static com.github.romanqed.finance.core.model.Direction.EXPENSE;
import static com.github.romanqed.finance.core.model.Direction.INCOME;
import static org.junit.jupiter.api.Assertions.*;

class StoredStatisticsServiceTest {
    @Test
    void emptyWalletAndEmptySelection() {
        var f = new Fixture();
        var empty = f.statistics.calculate(ALICE);
        assertMoney("0", empty.balance());
        assertMoney("0", empty.income());
        assertMoney("0", empty.expense());
        assertTrue(empty.categories().isEmpty());
        var salary = f.category("Salary", INCOME);
        f.add(salary, "100");
        assertEquals(empty, f.statistics.calculate(ALICE, Set.of()));
        assertTrue(f.statistics.calculate(BOB).categories().isEmpty());
    }

    @Test
    void specificationExample() {
        var f = new Fixture();
        var salary = f.category("Salary", INCOME);
        var bonus = f.category("Bonus", INCOME);
        var food = f.category("Food", EXPENSE);
        var entertainment = f.category("Entertainment", EXPENSE);
        var utilities = f.category("Utilities", EXPENSE);
        var taxi = f.category("Taxi", EXPENSE);
        f.add(salary, "20000");
        f.add(salary, "40000");
        f.add(bonus, "3000");
        f.add(food, "300");
        f.add(food, "500");
        f.add(entertainment, "3000");
        f.add(utilities, "3000");
        f.add(taxi, "1500");
        f.wallets.setBudget(ALICE, food.id(), money("4000"));
        f.wallets.setBudget(ALICE, entertainment.id(), money("3000"));
        f.wallets.setBudget(ALICE, utilities.id(), money("2500"));
        var stats = f.statistics.calculate(ALICE);
        assertMoney("63000", stats.income());
        assertMoney("8300", stats.expense());
        assertMoney("54700", stats.balance());
        assertEquals(List.of("Bonus", "Salary", "Entertainment", "Food", "Taxi", "Utilities"),
                stats.categories().stream().map(s -> s.category().name()).toList());
        var byName = new HashMap<String, CategoryStatistics>();
        stats.categories().forEach(s -> byName.put(s.category().name(), s));
        assertMoney("60000", byName.get("Salary").total());
        assertMoney("3000", byName.get("Bonus").total());
        assertMoney("800", byName.get("Food").total());
        assertMoney("3200", byName.get("Food").remaining());
        assertMoney("0", byName.get("Entertainment").remaining());
        assertMoney("-500", byName.get("Utilities").remaining());
        assertMoney("1500", byName.get("Taxi").total());
        assertNull(byName.get("Taxi").remaining());
        assertNull(byName.get("Salary").remaining());
        assertThrows(UnsupportedOperationException.class, () -> stats.categories().clear());
    }

    @Test
    void selectionIncludesUnusedCategoriesAndPreservesPrecision() {
        var f = new Fixture();
        var salary = f.category("Salary", INCOME);
        var food = f.category("Food", EXPENSE);
        var unused = f.category("Unused", EXPENSE);
        var other = f.category("Other", EXPENSE);
        f.add(salary, "100.10");
        f.add(food, "0.10");
        f.add(food, "0.20");
        f.add(other, "99");
        f.wallets.setBudget(ALICE, unused.id(), money("10"));
        var selected = f.statistics.calculate(ALICE, Set.of(salary.id(), food.id(), unused.id()));
        assertMoney("100.10", selected.income());
        assertMoney("0.30", selected.expense());
        assertMoney("99.80", selected.balance());
        assertEquals(3, selected.categories().size());
        assertMoney("0", selected.categories().getLast().total());
        assertMoney("10", selected.categories().getLast().remaining());
        assertMoney("-0.30", f.statistics.calculate(ALICE, Set.of(food.id())).balance());
    }

    @Test
    void rejectsUnknownOrNullSelection() {
        var f = new Fixture();
        var category = f.category("Food", EXPENSE);
        assertThrows(IllegalArgumentException.class,
                () -> f.statistics.calculate(ALICE, Set.of(category.id(), UUID.randomUUID())));
        assertThrows(NullPointerException.class, () -> f.statistics.calculate(ALICE, null));
        assertThrows(IllegalArgumentException.class, () -> f.statistics.calculate(BOB, Set.of(category.id())));
    }
}
