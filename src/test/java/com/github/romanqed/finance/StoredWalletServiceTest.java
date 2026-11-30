package com.github.romanqed.finance;

import com.github.romanqed.finance.core.model.Category;
import com.github.romanqed.finance.core.model.CategoryStatistics;
import com.github.romanqed.finance.core.model.Transaction;
import com.github.romanqed.finance.core.model.Wallet;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.github.romanqed.finance.TestSupport.*;
import static com.github.romanqed.finance.core.model.Direction.EXPENSE;
import static com.github.romanqed.finance.core.model.Direction.INCOME;
import static org.junit.jupiter.api.Assertions.*;

class StoredWalletServiceTest {
    @Test
    void loadsWalletWithoutCreatingOrReplacingIt() {
        var f = new Fixture();
        f.wallets.load(ALICE);
        assertEquals(1, f.walletStore.reads);
        assertTrue(f.walletStore.table.isEmpty());
        var cat = f.category("Salary", INCOME);
        f.add(cat, "100");
        var wallet = f.walletStore.table.get(ALICE);
        f.wallets.load(ALICE);
        assertSame(wallet, f.walletStore.table.get(ALICE));
        assertMoney("100", f.statistics.calculate(ALICE).balance());
    }

    @Test
    void categoryCreationIsScopedToOwnerAndDirection() {
        var f = new Fixture();
        var a = f.category("  Shared  ", INCOME);
        var b = f.category("Shared", EXPENSE);
        var c = f.wallets.createCategory(BOB, "Shared", INCOME);
        assertEquals("Shared", a.name());
        assertEquals(INCOME, a.direction());
        assertNull(a.budget());
        assertNotEquals(a.id(), b.id());
        assertNotEquals(a.id(), c.id());
        assertEquals(Set.of(a, b), Set.copyOf(f.wallets.snapshot(ALICE).categories().values()));
        assertEquals(Set.of(c), Set.copyOf(f.wallets.snapshot(BOB).categories().values()));
        assertThrows(IllegalArgumentException.class, () -> f.category("Shared", INCOME));
        assertThrows(IllegalArgumentException.class, () -> f.category(" Shared ", EXPENSE));
        assertNotNull(f.category("shared", INCOME));
    }

    @Test
    void rejectsUnknownOwnersAndInvalidCategories() {
        var f = new Fixture();
        assertThrows(IllegalArgumentException.class, () -> f.wallets.load(null));
        assertThrows(IllegalArgumentException.class, () -> f.wallets.load("missing"));
        for (var name : new String[]{null, "", " \t"}) {
            assertThrows(IllegalArgumentException.class, () -> f.category(name, INCOME));
        }
        assertThrows(NullPointerException.class, () -> f.category("Name", null));
        assertThrows(IllegalArgumentException.class, () -> f.wallets.renameCategory(ALICE, UUID.randomUUID(), "X"));
        assertThrows(IllegalArgumentException.class, () -> f.wallets.addTransaction(ALICE, UUID.randomUUID(), money("1")));
        assertTrue(f.wallets.snapshot(ALICE).categories().isEmpty());
    }

    @Test
    void renamePreservesIdDirectionBudgetAndHistory() {
        var f = new Fixture();
        var cat = f.category("Food", EXPENSE);
        f.category("Other", EXPENSE);
        f.category("Groceries", INCOME);
        f.wallets.setBudget(ALICE, cat.id(), money("100"));
        var txn = f.add(cat, "12.30");
        f.wallets.renameCategory(ALICE, cat.id(), " Groceries ");
        f.wallets.renameCategory(ALICE, cat.id(), "Groceries");
        var renamed = f.wallets.snapshot(ALICE).categories().get(cat.id());
        assertEquals(new Category(cat.id(), "Groceries", EXPENSE, money("100")), renamed);
        assertEquals(List.of(txn), f.wallets.snapshot(ALICE).transactions());
        assertMoney("12.30", f.statistics.calculate(ALICE, Set.of(cat.id())).expense());
        assertThrows(IllegalArgumentException.class, () -> f.wallets.renameCategory(ALICE, cat.id(), "Other"));
        assertThrows(IllegalArgumentException.class, () -> f.wallets.renameCategory(ALICE, cat.id(), " "));
        assertEquals(renamed, f.wallets.snapshot(ALICE).categories().get(cat.id()));
    }

    @Test
    void recordsPositiveAmountsAndUsesInjectedClock() {
        var f = new Fixture();
        var cat = f.category("Salary", INCOME);
        var first = f.add(cat, "0.01");
        var second = f.add(cat, "1.20");
        assertNotNull(first.id());
        assertNotEquals(first.id(), second.id());
        assertEquals(cat.id(), first.category());
        assertEquals(NOW, first.createdAt());
        assertMoney("0.01", first.amount());
        assertEquals(List.of(first, second), f.wallets.getTransactions(ALICE));
        assertEquals(List.of(), f.wallets.getTransactions(BOB));
        assertMoney("1.21", f.statistics.calculate(ALICE).balance());
        assertTrue(f.events.items.isEmpty());
    }

    @Test
    void rejectsNonpositiveAndNullAmountsAndBudgets() {
        var f = new Fixture();
        var cat = f.category("Food", EXPENSE);
        for (var amount : new java.math.BigDecimal[]{null, money("0"), money("-0.01")}) {
            assertThrows(IllegalArgumentException.class, () -> f.wallets.addTransaction(ALICE, cat.id(), amount));
            assertThrows(IllegalArgumentException.class, () -> f.wallets.setBudget(ALICE, cat.id(), amount));
            assertThrows(IllegalArgumentException.class, () -> f.wallets.transfer(ALICE, BOB, amount));
        }
        assertTrue(f.wallets.snapshot(ALICE).transactions().isEmpty());
        assertNull(f.wallets.snapshot(ALICE).categories().get(cat.id()).budget());
    }

    @Test
    void budgetsCanBeChangedAndRemovedOnlyForExpenses() {
        var f = new Fixture();
        var expense = f.category("Food", EXPENSE);
        var income = f.category("Salary", INCOME);
        assertThrows(IllegalArgumentException.class, () -> f.wallets.setBudget(ALICE, income.id(), money("1")));
        assertThrows(IllegalArgumentException.class, () -> f.wallets.removeBudget(ALICE, income.id()));
        assertThrows(IllegalArgumentException.class, () -> f.wallets.removeBudget(ALICE, UUID.randomUUID()));
        f.wallets.setBudget(ALICE, expense.id(), money("100"));
        f.wallets.setBudget(ALICE, expense.id(), money("200"));
        assertMoney("200", f.wallets.snapshot(ALICE).categories().get(expense.id()).budget());
        f.wallets.removeBudget(ALICE, expense.id());
        f.wallets.removeBudget(ALICE, expense.id());
        assertNull(f.wallets.snapshot(ALICE).categories().get(expense.id()).budget());
    }

    @Test
    void emitsBudgetEventsAtExactBoundaries() {
        var f = new Fixture();
        f.add(f.category("Salary", INCOME), "1000");
        var food = f.category("Food", EXPENSE);
        f.wallets.setBudget(ALICE, food.id(), money("100"));
        f.add(food, "79.99");
        assertTrue(f.events.items.isEmpty());
        f.add(food, "0.01");
        f.add(food, "20");
        f.add(food, "0.01");
        assertEquals(List.of("warning", "warning", "exceeded"),
                f.events.items.stream().map(Event::type).toList());
        var warning = (CategoryStatistics) f.events.items.getFirst().value();
        assertMoney("80", warning.total());
        assertMoney("20", warning.remaining());
        var exceeded = (CategoryStatistics) f.events.items.getLast().value();
        assertMoney("-0.01", exceeded.remaining());
        assertEquals(ALICE, f.events.items.getLast().owner());
    }

    @Test
    void loweringBudgetNotifiesAndRemovingItDisablesWarning() {
        var f = new Fixture();
        f.add(f.category("Salary", INCOME), "100");
        var food = f.category("Food", EXPENSE);
        f.add(food, "50");
        f.wallets.setBudget(ALICE, food.id(), money("60"));
        f.wallets.setBudget(ALICE, food.id(), money("40"));
        f.wallets.removeBudget(ALICE, food.id());
        f.add(food, "1");
        assertEquals(List.of("warning", "exceeded"), f.events.items.stream().map(Event::type).toList());
    }

    @Test
    void zeroAndNegativeBalanceAreAllowedAndNotified() {
        var f = new Fixture();
        var income = f.category("Salary", INCOME);
        var expense = f.category("Food", EXPENSE);
        f.add(income, "100");
        f.add(expense, "100");
        f.add(expense, "1.50");
        assertEquals(List.of("zero", "overspending"), f.events.items.stream().map(Event::type).toList());
        assertMoney("-1.50", (java.math.BigDecimal) f.events.items.getLast().value());
        assertMoney("-1.50", f.statistics.calculate(ALICE).balance());
        f.add(income, "2");
        assertEquals(2, f.events.items.size());
    }

    @Test
    void transferCreatesAndReusesCategoriesAndPreservesCombinedBalance() {
        var f = new Fixture();
        f.add(f.category("Salary", INCOME), "100");
        f.wallets.transfer(ALICE, BOB, money("20"));
        f.wallets.transfer(ALICE, BOB, money("80"));
        var a = f.wallets.snapshot(ALICE);
        var b = f.wallets.snapshot(BOB);
        assertEquals(2, a.categories().size());
        assertEquals(1, b.categories().size());
        assertEquals(3, a.transactions().size());
        assertEquals(2, b.transactions().size());
        var debit = a.transactions().get(1);
        var credit = b.transactions().getFirst();
        assertEquals(EXPENSE, a.categories().get(debit.category()).direction());
        assertEquals(INCOME, b.categories().get(credit.category()).direction());
        assertEquals("Transfers", a.categories().get(debit.category()).name());
        assertEquals("Transfers", b.categories().get(credit.category()).name());
        assertNotEquals(debit.id(), credit.id());
        assertEquals(NOW, debit.createdAt());
        assertEquals(debit.createdAt(), credit.createdAt());
        assertEquals(debit.amount(), credit.amount());
        assertEquals(debit.category(), a.transactions().getLast().category());
        assertEquals(credit.category(), b.transactions().getLast().category());
        assertMoney("0", f.statistics.calculate(ALICE).balance());
        assertMoney("100", f.statistics.calculate(BOB).balance());
        assertEquals(List.of(new Event("zero", ALICE, null)), f.events.items);
    }

    @Test
    void failedTransfersDoNotMutateEitherWallet() {
        var f = new Fixture();
        f.add(f.category("Salary", INCOME), "10");
        var before = f.wallets.snapshot(ALICE);
        var target = f.wallets.snapshot(BOB);
        assertThrows(IllegalArgumentException.class, () -> f.wallets.transfer(ALICE, ALICE, money("1")));
        assertThrows(IllegalArgumentException.class, () -> f.wallets.transfer(ALICE, "missing", money("1")));
        assertThrows(IllegalArgumentException.class, () -> f.wallets.transfer("missing", BOB, money("1")));
        assertThrows(IllegalStateException.class, () -> f.wallets.transfer(ALICE, BOB, money("10.01")));
        assertEquals(before, f.wallets.snapshot(ALICE));
        assertEquals(target, f.wallets.snapshot(BOB));
        assertTrue(f.events.items.isEmpty());
    }

    @Test
    void snapshotAndRestoreCopyCollectionsAndReplaceState() {
        var f = new Fixture();
        var cat = f.category("Salary", INCOME);
        f.add(cat, "10");
        var snapshot = f.wallets.snapshot(ALICE);
        f.add(cat, "20");
        assertEquals(1, snapshot.transactions().size());
        f.wallets.restore(ALICE, snapshot);
        assertMoney("10", f.statistics.calculate(ALICE).balance());
        snapshot.categories().clear();
        snapshot.transactions().clear();
        assertMoney("10", f.statistics.calculate(ALICE).balance());
        f.wallets.restore(ALICE, new Wallet());
        assertMoney("0", f.statistics.calculate(ALICE).balance());
        assertTrue(f.wallets.snapshot(ALICE).categories().isEmpty());
        assertTrue(f.events.items.isEmpty());
    }

    @Test
    void returnedCategoryAndTransactionListsAreImmutableSnapshots() {
        var f = new Fixture();
        var category = f.category("Food", EXPENSE);
        var categories = (List<Category>) f.wallets.getCategories(ALICE);
        var transactions = (List<Transaction>) f.wallets.getTransactions(ALICE);
        f.category("Other", INCOME);
        f.add(category, "1");
        assertEquals(List.of(category), categories);
        assertTrue(transactions.isEmpty());
        assertThrows(UnsupportedOperationException.class, categories::clear);
        assertThrows(UnsupportedOperationException.class, () -> transactions.add(f.wallets.snapshot(ALICE).transactions().getFirst()));
    }
}
