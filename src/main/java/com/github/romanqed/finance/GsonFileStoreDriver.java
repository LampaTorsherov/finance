package com.github.romanqed.finance;

import com.github.romanqed.finance.infra.FileStoreDriver;
import com.google.gson.Gson;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;

public final class GsonFileStoreDriver implements FileStoreDriver {
    private final Gson gson;

    public GsonFileStoreDriver(Gson gson) {
        this.gson = gson;
    }

    public GsonFileStoreDriver() {
        this(new Gson());
    }

    @Override
    public <T> T read(Type type, Reader reader) {
        return gson.fromJson(reader, type);
    }

    @Override
    public <T> void write(Writer writer, T t) {
        gson.toJson(t, writer);
    }
}
