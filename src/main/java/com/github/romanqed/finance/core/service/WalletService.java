package com.github.romanqed.finance.core.service;

import com.github.romanqed.finance.core.model.Category;
import com.github.romanqed.finance.core.model.Direction;
import com.github.romanqed.finance.core.model.Transaction;
import com.github.romanqed.finance.core.model.Wallet;

import java.math.BigDecimal;
import java.util.UUID;

public interface WalletService {

    void load(String owner);

    Category createCategory(String owner, String name, Direction direction);

    void renameCategory(String owner, UUID id, String name);

    Iterable<Category> getCategories(String owner);

    void setBudget(String owner, UUID category, BigDecimal budget);

    void removeBudget(String owner, UUID category);

    Transaction addTransaction(String owner, UUID category, BigDecimal amount);

    Iterable<Transaction> getTransactions(String owner);

    void transfer(String sender, String recipient, BigDecimal amount);

    Wallet snapshot(String owner);

    void restore(String owner, Wallet wallet);
}
