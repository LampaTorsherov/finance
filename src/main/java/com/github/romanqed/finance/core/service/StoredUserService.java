package com.github.romanqed.finance.core.service;

import com.github.romanqed.finance.core.model.User;

import java.time.Clock;
import java.util.regex.Pattern;

public final class StoredUserService implements UserService {
    private static final Pattern LOGIN = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9_-]{0,63}");
    private final Clock clock;
    private final Store<User> store;
    private final PasswordHasher hasher;

    public StoredUserService(Clock clock, Store<User> store, PasswordHasher hasher) {
        this.clock = clock;
        this.store = store;
        this.hasher = hasher;
    }

    @Override
    public User register(String login, String password) {
        if (login == null || !LOGIN.matcher(login).matches()) {
            throw new IllegalArgumentException("Invalid login: use 1-64 letters, digits, underscores or hyphens; start with a letter or digit");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Password must not be empty");
        }
        if (this.store.get(login) != null) {
            throw new IllegalArgumentException("User already exists");
        }
        var user = new User(login, this.clock.instant(), this.hasher.hash(password));
        this.store.put(user.login(), user);
        return user;
    }

    @Override
    public User login(String login, String password) {
        var user = login == null ? null : this.store.get(login);
        if (user == null || password == null || !this.hasher.verify(password, user.password())) {
            throw new IllegalArgumentException("Invalid login or password");
        }
        return user;
    }

    @Override
    public User get(String login) {
        return this.store.get(login);
    }
}
