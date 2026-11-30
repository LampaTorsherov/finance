package com.github.romanqed.finance;

import com.github.romanqed.finance.core.model.Category;
import com.github.romanqed.finance.core.model.CategoryStatistics;
import com.github.romanqed.finance.core.model.User;
import com.github.romanqed.finance.core.model.Wallet;
import com.github.romanqed.finance.infra.ConsoleEventListener;
import com.github.romanqed.finance.infra.DiskWalletService;
import com.github.romanqed.finance.infra.FileStore;
import com.github.romanqed.finance.infra.Pbkdf2PasswordHasher;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

import static com.github.romanqed.finance.TestSupport.*;
import static com.github.romanqed.finance.core.model.Direction.EXPENSE;
import static org.junit.jupiter.api.Assertions.*;

class InfrastructureTest {
    @TempDir
    Path dir;

    static GsonFileStoreDriver driver() {
        return new GsonFileStoreDriver(new GsonBuilder()
                .registerTypeAdapter(Instant.class, new InstantTypeAdapter().nullSafe()).create());
    }

    @Test
    void unusedStoreDoesNotTouchDisk() {
        var path = this.dir.resolve("missing/users.json");
        try (var store = new FileStore<>(User.class, path, driver())) {
            assertFalse(Files.exists(path.getParent()));
        }
        assertFalse(Files.exists(path));
    }

    @Test
    void fileStoreLoadsLazilyAndSavesOnClose() throws IOException {
        var path = this.dir.resolve("nested/users.json");
        var alice = new User(ALICE, NOW, "hash1");
        var bob = new User(BOB, NOW.plusSeconds(1), "hash2");
        try (var store = new FileStore<>(User.class, path, driver())) {
            assertNull(store.get("missing"));
            store.put(ALICE, alice);
            store.put(BOB, bob);
            assertSame(alice, store.get(ALICE));
            assertFalse(Files.exists(path));
        }
        assertTrue(Files.exists(path));
        try (var store = new FileStore<>(User.class, path, driver())) {
            assertEquals(alice, store.get(ALICE));
            assertEquals(bob, store.get(BOB));
            var updated = new User(ALICE, NOW, "new hash");
            store.put(ALICE, updated);
            assertSame(updated, store.get(ALICE));
            assertFalse(Files.readString(path).contains("new hash"));
        }
        try (var store = new FileStore<>(User.class, path, driver())) {
            assertEquals("new hash", store.get(ALICE).password());
            assertEquals(bob, store.get(BOB));
        }
    }

    @Test
    void lazyReadSeesFileCreatedAfterConstructionAndCachesIt() throws IOException {
        var path = this.dir.resolve("late.json");
        var gson = new GsonFileStoreDriver();
        try (var store = new FileStore<>(String.class, path, gson)) {
            Files.writeString(path, "{\"a\":\"first\"}");
            assertEquals("first", store.get("a"));
            Files.writeString(path, "{\"a\":\"second\"}");
            assertEquals("first", store.get("a"));
            store.put("b", "cached");
        }
        try (var store = new FileStore<>(String.class, path, gson)) {
            assertEquals("first", store.get("a"));
            assertEquals("cached", store.get("b"));
        }
    }

    @Test
    void walletStorePreservesTypedKeysDecimalsAndTimestamps() {
        var path = this.dir.resolve("wallets.json");
        var f = new Fixture();
        var food = f.category("Продукты", EXPENSE);
        f.wallets.setBudget(ALICE, food.id(), money("100.50"));
        f.add(food, "3.25");
        var wallet = f.wallets.snapshot(ALICE);
        try (var store = new FileStore<>(Wallet.class, path, driver())) {
            store.put(ALICE, wallet);
            store.put(BOB, new Wallet());
        }
        try (var store = new FileStore<>(Wallet.class, path, driver())) {
            var loaded = store.get(ALICE);
            assertEquals(wallet, loaded);
            assertEquals(food.id(), loaded.categories().keySet().iterator().next());
            assertEquals(NOW, loaded.transactions().getFirst().createdAt());
            assertEquals(new Wallet(), store.get(BOB));
        }
    }

    @Test
    void walletIoRoundTripAndOverwrite() throws IOException {
        var f = new Fixture();
        var food = f.category("Еда", EXPENSE);
        f.add(food, "12.30");
        var io = new DiskWalletService(driver());
        var path = this.dir.resolve("wallet backup.json");
        var wallet = f.wallets.snapshot(ALICE);
        io.write(path, wallet);
        assertEquals(wallet, io.read(path));
        assertTrue(Files.readString(path).contains("Еда"));
        io.write(path, new Wallet());
        assertEquals(new Wallet(), io.read(path));
    }

    @Test
    void reportsReadWriteAndDirectoryErrors() throws IOException {
        var io = new DiskWalletService(driver());
        var read = assertThrows(RuntimeException.class, () -> io.read(this.dir.resolve("missing.json")));
        assertEquals("Cannot read file", read.getMessage());
        assertInstanceOf(IOException.class, read.getCause());
        var write = assertThrows(RuntimeException.class,
                () -> io.write(this.dir.resolve("missing/wallet.json"), new Wallet()));
        assertEquals("Cannot write file", write.getMessage());
        assertInstanceOf(IOException.class, write.getCause());
        var file = Files.writeString(this.dir.resolve("not-a-directory"), "file");
        try (var store = new FileStore<>(User.class, file.resolve("users.json"), driver())) {
            var error = assertThrows(RuntimeException.class, () -> store.get(ALICE));
            assertEquals("Cannot create store directory", error.getMessage());
        }
    }

    @Test
    void malformedJsonFailsWithoutOverwritingIt() throws IOException {
        var path = Files.writeString(this.dir.resolve("broken.json"), "{\"a\":");
        try (var store = new FileStore<>(User.class, path, driver())) {
            assertThrows(JsonSyntaxException.class, () -> store.get(ALICE));
        }
        assertEquals("{\"a\":", Files.readString(path));
        assertThrows(JsonSyntaxException.class, () -> new DiskWalletService(driver()).read(path));
    }

    @Test
    void closeFailureIsReportedAndSecondCloseIsNoop() throws IOException {
        var path = this.dir.resolve("store.json");
        var store = new FileStore<>(String.class, path, new GsonFileStoreDriver());
        store.put("a", "value");
        Files.createDirectory(path);
        assertEquals("Cannot write file", assertThrows(RuntimeException.class, store::close).getMessage());
        assertDoesNotThrow(store::close);
    }

    @Test
    void instantAdapterRoundTripAndInvalidValue() {
        var driver = driver();
        var out = new StringWriter();
        var instant = Instant.parse("2026-01-02T03:04:05.123456789Z");
        driver.write(out, instant);
        assertEquals("\"2026-01-02T03:04:05.123456789Z\"", out.toString());
        assertEquals(instant, driver.read(Instant.class, new StringReader(out.toString())));
        assertNull(driver.read(Instant.class, new StringReader("null")));
        assertThrows(DateTimeParseException.class,
                () -> driver.read(Instant.class, new StringReader("\"invalid\"")));
        var plain = new GsonFileStoreDriver();
        var text = new StringWriter();
        plain.write(text, "Привет");
        assertEquals("Привет", plain.read(String.class, new StringReader(text.toString())));
    }

    @Test
    void passwordHashIsSaltedAndVerifiable() {
        var hasher = new Pbkdf2PasswordHasher();
        var hash = hasher.hash("Пароль with spaces");
        var second = hasher.hash("Пароль with spaces");
        assertNotEquals(hash, second);
        assertTrue(hasher.verify("Пароль with spaces", hash));
        assertTrue(hasher.verify("Пароль with spaces", second));
        assertFalse(hasher.verify("wrong", hash));
        var parts = hash.split(":");
        assertEquals(2, parts.length);
        assertEquals(16, Base64.getDecoder().decode(parts[0]).length);
        assertEquals(32, Base64.getDecoder().decode(parts[1]).length);
        assertThrows(NullPointerException.class, () -> hasher.hash(null));
    }

    @Test
    void passwordHasherRejectsMalformedEncodings() {
        var hasher = new Pbkdf2PasswordHasher();
        var salt = Base64.getEncoder().encodeToString(new byte[16]);
        var hash = Base64.getEncoder().encodeToString(new byte[32]);
        assertFalse(hasher.verify(null, salt + ":" + hash));
        assertFalse(hasher.verify("pw", null));
        for (var invalid : new String[]{"", "abc", "a:b:c", "!?:" + hash, salt + ":!?", ":" + hash,
                salt + ":", "AA==:" + hash, salt + ":AA=="}) {
            assertFalse(hasher.verify("pw", invalid), invalid);
        }
        assertFalse(hasher.verify("pw", salt + ":" + hash));
    }

    @Test
    void consoleListenerPrintsAllNotifications() {
        var old = System.out;
        var buffer = new ByteArrayOutputStream();
        try (var out = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(out);
            var listener = new ConsoleEventListener();
            var food = new Category(UUID.randomUUID(), "Food", EXPENSE, money("100"));
            listener.onBudgetWarning(ALICE, new CategoryStatistics(food, money("80")));
            listener.onBudgetExceeded(ALICE, new CategoryStatistics(food, money("120")));
            listener.onOverspending(ALICE, money("-20"));
            listener.onZeroBalance(BOB);
            listener.onBudgetExceeded(ALICE, new CategoryStatistics(
                    new Category(UUID.randomUUID(), "No budget", EXPENSE, null), money("1")));
        } finally {
            System.setOut(old);
        }
        var text = buffer.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("alice: category 'Food' has reached at least 80%"), text);
        assertTrue(text.contains("Spent: 80, budget: 100, remaining: 20"), text);
        assertTrue(text.contains("budget for category 'Food' exceeded by 20"), text);
        assertTrue(text.contains("expenses exceed income. Current balance: -20"), text);
        assertTrue(text.contains("bob: wallet balance is zero"), text);
        assertTrue(text.contains("'No budget' exceeded by 0"), text);
    }
}
