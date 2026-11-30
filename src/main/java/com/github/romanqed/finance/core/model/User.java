package com.github.romanqed.finance.core.model;

import java.time.Instant;

public record User(String login, Instant createdAt, String password) {
}
