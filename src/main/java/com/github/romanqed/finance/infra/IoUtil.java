package com.github.romanqed.finance.infra;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class IoUtil {
    static <T> T read(Type type, Path path, FileStoreDriver driver) {
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return driver.read(type, reader);
        } catch (IOException e) {
            throw new RuntimeException("Cannot read file", e);
        }
    }

    static <T> void write(Path path, T t, FileStoreDriver driver) {
        try (var writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            driver.write(writer, t);
        } catch (IOException e) {
            throw new RuntimeException("Cannot write file", e);
        }
    }
}
