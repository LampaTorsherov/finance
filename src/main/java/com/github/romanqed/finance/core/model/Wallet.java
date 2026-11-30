package com.github.romanqed.finance.core.model;

import java.util.*;

public record Wallet(Map<UUID, Category> categories, List<Transaction> transactions) {

    public Wallet() {
        this(new HashMap<>(), new ArrayList<>());
    }
}
