package com.github.romanqed.finance.core.service;

import com.github.romanqed.finance.core.model.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

public final class StoredWalletService implements WalletService {
    private static final BigDecimal WARNING_THRESHOLD = new BigDecimal("0.8");
    private static final String TRANSFER_CATEGORY = "Transfers";
    private final Clock clock;
    private final Store<Wallet> store;
    private final UserService users;
    private final StatisticsService statistics;
    private final EventListener listener;

    public StoredWalletService(Clock clock, Store<Wallet> store, UserService users, StatisticsService statistics, EventListener listener) {
        this.clock = clock;
        this.store = store;
        this.users = users;
        this.statistics = statistics;
        this.listener = listener;
    }

    private static Category requireCategory(Wallet wallet, UUID id) {
        var category = wallet.categories().get(id);
        if (category == null) {
            throw new IllegalArgumentException("Unknown category: " + id);
        }
        return category;
    }

    private static String validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name must not be empty");
        }
        return name.strip();
    }

    private static void validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
    }

    private static Category findCategory(Wallet wallet, String name, Direction direction) {
        for (var category : wallet.categories().values()) {
            if (category.direction() == direction && category.name().equals(name)) {
                return category;
            }
        }
        return null;
    }

    private static Category createCategory(Wallet wallet, String name, Direction direction) {
        var category = new Category(UUID.randomUUID(), name, direction, null);
        wallet.categories().put(category.id(), category);
        return category;
    }

    private static Category getTransferCategory(Wallet wallet, Direction direction) {
        var category = findCategory(wallet, TRANSFER_CATEGORY, direction);
        return category == null ? createCategory(wallet, TRANSFER_CATEGORY, direction) : category;
    }

    private static Transaction appendTransaction(Wallet wallet, UUID category, BigDecimal amount, Instant now) {
        var transaction = new Transaction(UUID.randomUUID(), category, amount, now);
        wallet.transactions().add(transaction);
        return transaction;
    }

    private static void validateWallet(Wallet wallet) {
        if (wallet == null || wallet.categories() == null || wallet.transactions() == null) {
            throw new IllegalArgumentException("Invalid wallet");
        }
        var names = new EnumMap<Direction, Set<String>>(Direction.class);
        for (var entry : wallet.categories().entrySet()) {
            var id = entry.getKey();
            var category = entry.getValue();
            if (id == null || category == null || !id.equals(category.id()) || category.direction() == null) {
                throw new IllegalArgumentException("Invalid category");
            }
            var name = validateName(category.name());
            if (!name.equals(category.name())) {
                throw new IllegalArgumentException("Invalid category name");
            }
            var set = names.computeIfAbsent(category.direction(), _ -> new HashSet<>());
            if (!set.add(name)) {
                throw new IllegalArgumentException("Duplicate category: " + name);
            }
            var budget = category.budget();
            if (budget != null) {
                if (category.direction() != Direction.EXPENSE) {
                    throw new IllegalArgumentException("Income category cannot have a budget");
                }
                validateAmount(budget);
            }
        }
        var ids = new HashSet<UUID>();
        for (var transaction : wallet.transactions()) {
            if (transaction == null || transaction.id() == null || transaction.createdAt() == null) {
                throw new IllegalArgumentException("Invalid transaction");
            }
            if (!ids.add(transaction.id())) {
                throw new IllegalArgumentException("Duplicate transaction: " + transaction.id());
            }
            if (!wallet.categories().containsKey(transaction.category())) {
                throw new IllegalArgumentException("Unknown category: " + transaction.category());
            }
            validateAmount(transaction.amount());
        }
    }

    private void requireUser(String owner) {
        if (owner == null || this.users.get(owner) == null) {
            throw new IllegalArgumentException("Unknown user: " + owner);
        }
    }

    private Wallet getWallet(String owner) {
        this.requireUser(owner);
        var wallet = this.store.get(owner);
        return wallet == null ? new Wallet() : wallet;
    }

    private void notifyBudget(String owner, CategoryStatistics stats) {
        var budget = stats.category().budget();
        if (budget == null) {
            return;
        }
        var total = stats.total();
        if (total.compareTo(budget) > 0) {
            this.listener.onBudgetExceeded(owner, stats);
        } else if (total.compareTo(budget.multiply(WARNING_THRESHOLD)) >= 0) {
            this.listener.onBudgetWarning(owner, stats);
        }
    }

    private void notifyTransaction(String owner, UUID category) {
        var stats = this.statistics.calculate(owner);
        for (var item : stats.categories()) {
            if (item.category().id().equals(category)) {
                this.notifyBudget(owner, item);
                break;
            }
        }
        var balance = stats.balance();
        if (balance.signum() < 0) {
            this.listener.onOverspending(owner, balance);
        } else if (balance.signum() == 0) {
            this.listener.onZeroBalance(owner);
        }
    }

    @Override
    public void load(String owner) {
        this.getWallet(owner);
    }

    @Override
    public Category createCategory(String owner, String name, Direction direction) {
        var wallet = this.getWallet(owner);
        name = validateName(name);
        Objects.requireNonNull(direction, "Direction is null");
        if (findCategory(wallet, name, direction) != null) {
            throw new IllegalArgumentException("Category already exists");
        }
        var category = createCategory(wallet, name, direction);
        this.store.put(owner, wallet);
        return category;
    }

    @Override
    public void renameCategory(String owner, UUID id, String name) {
        var wallet = this.getWallet(owner);
        var category = requireCategory(wallet, id);
        name = validateName(name);
        var existing = findCategory(wallet, name, category.direction());
        if (existing != null && !existing.id().equals(id)) {
            throw new IllegalArgumentException("Category already exists");
        }
        wallet.categories().put(id, new Category(id, name, category.direction(), category.budget()));
        this.store.put(owner, wallet);
    }

    @Override
    public Iterable<Category> getCategories(String owner) {
        return List.copyOf(this.getWallet(owner).categories().values());
    }

    @Override
    public void setBudget(String owner, UUID category, BigDecimal budget) {
        validateAmount(budget);
        var wallet = this.getWallet(owner);
        var previous = requireCategory(wallet, category);
        if (previous.direction() != Direction.EXPENSE) {
            throw new IllegalArgumentException("Budget can only be set for expense categories");
        }
        wallet.categories().put(category, new Category(category, previous.name(), previous.direction(), budget));
        this.store.put(owner, wallet);
        var stats = this.statistics.calculate(owner, Set.of(category));
        this.notifyBudget(owner, stats.categories().getFirst());
    }

    @Override
    public void removeBudget(String owner, UUID category) {
        var wallet = this.getWallet(owner);
        var previous = requireCategory(wallet, category);
        if (previous.direction() != Direction.EXPENSE) {
            throw new IllegalArgumentException("Budget can only be removed from expense categories");
        }
        wallet.categories().put(category, new Category(category, previous.name(), previous.direction(), null));
        this.store.put(owner, wallet);
    }

    @Override
    public Transaction addTransaction(String owner, UUID category, BigDecimal amount) {
        validateAmount(amount);
        var wallet = this.getWallet(owner);
        requireCategory(wallet, category);
        var transaction = appendTransaction(wallet, category, amount, this.clock.instant());
        this.store.put(owner, wallet);
        this.notifyTransaction(owner, category);
        return transaction;
    }

    @Override
    public Iterable<Transaction> getTransactions(String owner) {
        return List.copyOf(this.getWallet(owner).transactions());
    }

    @Override
    public void transfer(String sender, String recipient, BigDecimal amount) {
        validateAmount(amount);
        if (Objects.equals(sender, recipient)) {
            throw new IllegalArgumentException("Cannot transfer to yourself");
        }
        var source = this.getWallet(sender);
        var target = this.getWallet(recipient);
        if (this.statistics.calculate(sender).balance().compareTo(amount) < 0) {
            throw new IllegalStateException("Insufficient balance");
        }
        var expense = getTransferCategory(source, Direction.EXPENSE);
        var income = getTransferCategory(target, Direction.INCOME);
        var now = this.clock.instant();
        appendTransaction(source, expense.id(), amount, now);
        appendTransaction(target, income.id(), amount, now);
        this.store.put(sender, source);
        this.store.put(recipient, target);
        this.notifyTransaction(sender, expense.id());
        this.notifyTransaction(recipient, income.id());
    }

    @Override
    public Wallet snapshot(String owner) {
        var wallet = this.getWallet(owner);
        return new Wallet(new HashMap<>(wallet.categories()), new ArrayList<>(wallet.transactions()));
    }

    @Override
    public void restore(String owner, Wallet wallet) {
        this.requireUser(owner);
        validateWallet(wallet);
        var copy = new Wallet(new HashMap<>(wallet.categories()), new ArrayList<>(wallet.transactions()));
        this.store.put(owner, copy);
    }
}
