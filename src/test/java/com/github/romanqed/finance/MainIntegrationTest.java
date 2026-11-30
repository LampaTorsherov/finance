package com.github.romanqed.finance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.github.romanqed.finance.ConsoleApplicationTest.contains;
import static org.junit.jupiter.api.Assertions.*;

class MainIntegrationTest {
    @TempDir
    Path dir;

    private static String run(Path storage, String script) {
        var oldIn = System.in;
        var oldOut = System.out;
        var buffer = new ByteArrayOutputStream();
        try (var out = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setIn(new ByteArrayInputStream(script.getBytes(StandardCharsets.UTF_8)));
            System.setOut(out);
            Main.main(new String[]{storage.toString()});
        } finally {
            System.setIn(oldIn);
            System.setOut(oldOut);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    @Test
    void fullApplicationPersistsTransfersBudgetsAndSnapshotsAcrossRestarts() throws IOException {
        var storage = this.dir.resolve("store");
        var backup = this.dir.resolve("wallet backup.json");
        var first = run(storage, """
                register alice secretA
                register bob secretB
                login alice secretA
                category create income Salary
                category create expense Food
                budget Food 100
                income Salary 1000
                expense Food 80
                expense Food 30
                transfer bob 200
                export "%s"
                balance
                exit
                """.formatted(backup));
        contains(first, "[WARNING] alice: category 'Food' has reached at least 80%",
                "budget for category 'Food' exceeded by 10", "Transfer completed", "Wallet exported", "Balance: 690");
        assertFalse(first.contains("Error:"), first);
        var users = storage.resolve("users.json");
        var wallets = storage.resolve("wallets.json");
        assertTrue(Files.isRegularFile(users));
        assertTrue(Files.isRegularFile(wallets));
        assertTrue(Files.isRegularFile(backup));
        assertFalse(Files.readString(users).contains("secretA"));
        assertFalse(Files.readString(users).contains("secretB"));
        var second = run(storage, """
                login bob secretB
                balance
                history
                login alice wrong
                balance
                login alice secretA
                stats
                income Salary 50
                balance
                import "%s"
                balance
                exit
                """.formatted(backup));
        contains(second, "Current user: bob", "Balance: 200", "Transfers", "Invalid login or password",
                "Current user: alice", "Total income: 1000", "Total expenses: 310", "Balance: 690",
                "Balance: 740", "Wallet imported");
        assertEquals(1, second.split("Error:", -1).length - 1, second);
        var third = run(storage, "login alice secretA\nbalance\nlogin bob secretB\nbalance\n");
        contains(third, "Balance: 690", "Balance: 200", "Goodbye!");
        assertFalse(third.contains("Error:"), third);
    }

    @Test
    void registrationAndFailedLoginDoNotInitializeWalletStore() {
        var storage = this.dir.resolve("lazy");
        var first = run(storage, "register alice secret\nlogin alice wrong\nexit\n");
        contains(first, "User registered: alice", "Invalid login or password");
        assertTrue(Files.exists(storage.resolve("users.json")));
        assertFalse(Files.exists(storage.resolve("wallets.json")));
        var second = run(storage, "login alice secret\nbalance\nexit\n");
        contains(second, "Current user: alice", "Balance: 0");
        assertTrue(Files.exists(storage.resolve("wallets.json")));
    }

    @Test
    void invalidDiskImportDoesNotReplaceCurrentWallet() throws IOException {
        var bad = Files.writeString(this.dir.resolve("bad.json"), "{\"categories\":{},\"transactions\":null}");
        var malformed = Files.writeString(this.dir.resolve("malformed.json"), "{");
        var out = run(this.dir.resolve("storage"), """
                register alice secret
                login alice secret
                category create income Salary
                income Salary 100
                import "%s"
                import "%s"
                balance
                exit
                """.formatted(bad, malformed));
        contains(out, "Error: Invalid wallet", "Balance: 100");
        assertEquals(2, out.split("Error:", -1).length - 1, out);
    }
}
