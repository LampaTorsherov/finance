package com.github.romanqed.finance.core.service;

public interface PasswordHasher {

    String hash(String password);

    boolean verify(String password, String hash);
}
