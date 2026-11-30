package com.github.romanqed.finance;

import com.github.romanqed.finance.core.model.Category;
import com.github.romanqed.finance.core.model.Transaction;
import com.github.romanqed.finance.core.model.Wallet;
import org.junit.jupiter.api.Test;

import java.util.*;

import static com.github.romanqed.finance.TestSupport.*;
import static com.github.romanqed.finance.core.model.Direction.EXPENSE;
import static com.github.romanqed.finance.core.model.Direction.INCOME;
import static org.junit.jupiter.api.Assertions.*;

class WalletRestoreTest {
    private static Wallet wallet(Category category, Transaction... transactions) {
        return new Wallet(Map.of(category.id(), category), Arrays.asList(transactions));
    }

    private static void rejected(Wallet... candidates) {
        var f = new Fixture();
        f.add(f.category("Salary", INCOME), "100");
        var before = f.wallets.snapshot(ALICE);
        for (var candidate : candidates) {
            assertThrows(IllegalArgumentException.class, () -> f.wallets.restore(ALICE, candidate));
            assertEquals(before, f.wallets.snapshot(ALICE));
            assertTrue(f.events.items.isEmpty());
        }
    }

    @Test
    void rejectsMissingCollectionsAndNullWallet() {
        rejected(null, new Wallet(null, List.of()), new Wallet(Map.of(), null));
    }

    @Test
    void rejectsNullOrMismatchedCategoryIdsAndDirections() {
        var id = UUID.randomUUID();
        var cat = new Category(id, "Food", EXPENSE, null);
        var nullKey = new HashMap<UUID, Category>();
        nullKey.put(null, cat);
        var nullValue = new HashMap<UUID, Category>();
        nullValue.put(id, null);
        rejected(new Wallet(nullKey, List.of()), new Wallet(nullValue, List.of()),
                new Wallet(Map.of(UUID.randomUUID(), cat), List.of()),
                new Wallet(Map.of(id, new Category(null, "Food", EXPENSE, null)), List.of()),
                wallet(new Category(id, "Food", null, null)));
    }

    @Test
    void rejectsInvalidNamesAndDuplicateCategories() {
        var id = UUID.randomUUID();
        var other = UUID.randomUUID();
        rejected(wallet(new Category(id, null, EXPENSE, null)),
                wallet(new Category(id, " ", EXPENSE, null)),
                wallet(new Category(id, " Food ", EXPENSE, null)),
                new Wallet(Map.of(id, new Category(id, "Food", EXPENSE, null),
                        other, new Category(other, "Food", EXPENSE, null)), List.of()));
    }

    @Test
    void rejectsInvalidBudgets() {
        var id = UUID.randomUUID();
        rejected(wallet(new Category(id, "Food", EXPENSE, money("0"))),
                wallet(new Category(id, "Food", EXPENSE, money("-1"))),
                wallet(new Category(id, "Salary", INCOME, money("10"))));
    }

    @Test
    void rejectsInvalidTransactionsAndReferences() {
        var cat = new Category(UUID.randomUUID(), "Food", EXPENSE, null);
        var id = UUID.randomUUID();
        var txn = new Transaction(id, cat.id(), money("1"), NOW);
        rejected(wallet(cat, (Transaction) null),
                wallet(cat, new Transaction(null, cat.id(), money("1"), NOW)),
                wallet(cat, new Transaction(id, cat.id(), money("1"), null)),
                wallet(cat, txn, txn),
                wallet(cat, new Transaction(id, UUID.randomUUID(), money("1"), NOW)),
                new Wallet(new HashMap<>(Map.of(cat.id(), cat)),
                        List.of(new Transaction(id, null, money("1"), NOW))),
                wallet(cat, new Transaction(id, cat.id(), null, NOW)),
                wallet(cat, new Transaction(id, cat.id(), money("0"), NOW)),
                wallet(cat, new Transaction(id, cat.id(), money("-1"), NOW)));
    }

    @Test
    void permitsOverspendingAndSameNameInDifferentDirections() {
        var f = new Fixture();
        var expense = new Category(UUID.randomUUID(), "Shared", EXPENSE, money("10"));
        var income = new Category(UUID.randomUUID(), "Shared", INCOME, null);
        var snapshot = new Wallet(Map.of(expense.id(), expense, income.id(), income),
                List.of(new Transaction(UUID.randomUUID(), expense.id(), money("20"), NOW)));
        f.wallets.restore(ALICE, snapshot);
        assertEquals(snapshot, f.wallets.snapshot(ALICE));
        assertMoney("-20", f.statistics.calculate(ALICE).balance());
        assertTrue(f.events.items.isEmpty());
        assertThrows(IllegalArgumentException.class, () -> f.wallets.restore("missing", snapshot));
    }
}
