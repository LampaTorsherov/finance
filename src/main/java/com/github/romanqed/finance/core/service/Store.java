package com.github.romanqed.finance.core.service;

public interface Store<T> {
    T get(String key);

    void put(String key, T t);
}
