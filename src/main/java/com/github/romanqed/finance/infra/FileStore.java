package com.github.romanqed.finance.infra;

import com.github.romanqed.finance.core.service.Store;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class FileStore<T> implements Store<T>, AutoCloseable {
    private final TypeToken<?> type;
    private final Path file;
    private final FileStoreDriver driver;
    private Map<String, T> table;

    public FileStore(Class<T> type, Path file, FileStoreDriver driver) {
        this.type = TypeToken.getParameterized(Map.class, String.class, type);
        this.file = file;
        this.driver = driver;
    }

    private void init() {
        if (this.table != null) {
            return;
        }
        var parent = this.file.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new RuntimeException("Cannot create store directory", e);
            }
        }
        // Driver must return not-null objects by contract
        this.table = Files.exists(this.file) ?
                IoUtil.read(this.type.getType(), this.file, this.driver) :
                new HashMap<>();
    }

    @Override
    public void close() {
        if (this.table == null) {
            return;
        }
        try {
            IoUtil.write(this.file, this.table, this.driver);
        } finally {
            this.table = null;
        }
    }

    @Override
    public T get(String key) {
        this.init();
        return this.table.get(key);
    }

    @Override
    public void put(String key, T t) {
        this.init();
        this.table.put(key, t);
    }
}
