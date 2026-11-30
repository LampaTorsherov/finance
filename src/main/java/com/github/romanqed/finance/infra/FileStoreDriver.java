package com.github.romanqed.finance.infra;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;

public interface FileStoreDriver {
    <T> T read(Type type, Reader reader);

    <T> void write(Writer writer, T t);
}
