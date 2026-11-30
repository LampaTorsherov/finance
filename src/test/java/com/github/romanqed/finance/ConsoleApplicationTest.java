package com.github.romanqed.finance;

import com.github.romanqed.finance.core.model.Wallet;
import com.github.romanqed.finance.core.service.WalletIoService;
import com.github.romanqed.finance.ui.ConsoleApplication;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;

import static com.github.romanqed.finance.TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class ConsoleApplicationTest {
    static String run(ConsoleApplication console, String script) {
        var bytes = new ByteArrayOutputStream();
        try (var scanner = new Scanner(script); var out = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            console.run(scanner, out);
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }

    private static ConsoleApplication app(Fixture f, WalletIoService io) {
        return new ConsoleApplication(f.users, f.wallets, f.statistics, io);
    }

    static void contains(String actual, String... expected) {
        for (var s : expected) {
            assertTrue(actual.contains(s), "Missing: " + s + "\n" + actual);
        }
    }

    @Test
    void helpEmptyInputAndExit() {
        var f = new Fixture();
        var out = run(app(f, new MemoryIo()), "\n  \t\nhelp\nexit\nregister ignored pw\n");
        contains(out, "Personal Finance", "register <login> <password>", "Examples:", "Goodbye!");
        assertFalse(out.contains("Error:"), out);
        assertNull(f.users.get("ignored"));
    }

    @Test
    void accountSessionAndFailedLogin() {
        var f = new Fixture();
        var out = run(app(f, new MemoryIo()), """
                whoami
                register charlie "pass word"
                balance
                login charlie "pass word"
                whoami
                login alice wrong
                whoami
                login bob secret
                whoami
                logout
                whoami
                balance
                """);
        contains(out, "User registered: charlie", "No user selected", "Current user: charlie",
                "Invalid login or password", "Current user: bob", "User session cleared", "Goodbye!");
        assertEquals(3, out.split("Current user: charlie", -1).length - 1, out);
        assertEquals(2, out.split("Error: No user selected", -1).length - 1, out);
        assertEquals(2, f.walletStore.reads);
    }

    @Test
    void allFinanceCommandsAndQuotedArguments() {
        var f = new Fixture();
        var out = run(app(f, new MemoryIo()), """
                login alice secret
                category list
                history
                stats
                category create INCOME Salary
                category create expense "Public transport"
                category create expense Food
                income Salary 1000.25
                expense "Public transport" 150.50
                expense Food 10
                budget "Public transport" 200
                budget set Food 100
                budget remove Food
                category rename expense "Public transport" "Travel costs"
                category list
                stats
                stats Salary "Travel costs" Salary
                history
                balance
                transfer bob 100
                balance
                login bob secret
                balance
                exit
                """);
        assertFalse(out.contains("Error:"), out);
        contains(out, "No data", "Category created: Public transport", "INCOME recorded: 1000.25",
                "EXPENSE recorded: 150.50", "Budget updated", "Budget removed", "Category renamed",
                "Travel costs", "Remaining", "Total income: 1000.25", "Total expenses: 160.50",
                "Selected categories balance: 849.75", "Balance: 839.75", "Transfer completed",
                "Balance: 739.75", "Balance: 100", "Date", "Direction");
        assertMoney("739.75", f.statistics.calculate(ALICE).balance());
        assertMoney("100", f.statistics.calculate(BOB).balance());
    }

    @Test
    void statsSelectsBothDirectionsForSameName() {
        var f = new Fixture();
        var out = run(app(f, new MemoryIo()), """
                login alice secret
                category create income Shared
                category create expense Shared
                category create expense Other
                income Shared 20
                expense Shared 5
                expense Other 2
                stats Shared Shared
                """);
        contains(out, "Total income: 20", "Total expenses: 5", "Selected categories balance: 15");
        assertFalse(out.contains("Error:"), out);
    }

    @Test
    void exportsImportsAndRejectsBrokenSnapshotWithoutDataLoss() {
        var f = new Fixture();
        var io = new MemoryIo();
        io.files.put(Path.of("bad.json"), new Wallet(null, null));
        var out = run(app(f, io), """
                login alice secret
                category create income Salary
                income Salary 100
                export "my backup.json"
                income Salary 50
                import bad.json
                balance
                import missing.json
                balance
                import "my backup.json"
                balance
                export "my backup.json"
                """);
        contains(out, "Wallet exported", "Error: Invalid wallet", "Error: Missing snapshot", "Balance: 150",
                "Wallet imported", "Balance: 100");
        assertMoney("100", f.statistics.calculate(ALICE).balance());
        assertEquals(1, io.files.get(Path.of("my backup.json")).transactions().size());
    }

    @Test
    void badCommandsReportErrorsAndKeepLoopAlive() {
        var f = new Fixture();
        var out = run(app(f, new MemoryIo()), """
                nonsense
                register
                login alice
                logout extra
                whoami extra
                help extra
                exit extra
                category list
                login alice secret
                category
                category invalid
                category list extra
                category create foo Name
                category create expense
                category create expense ""
                category create expense Food
                category rename expense Food
                category rename expense Unknown New
                category create income Salary
                income Food 1
                expense Missing 1
                expense Food nonsense
                expense Food 0
                expense Food -1
                expense Food
                budget
                budget set Food nonsense
                budget remove Salary
                balance extra
                history extra
                stats Missing
                transfer
                transfer bob 100
                export
                import
                category create expense "unclosed
                balance
                exit
                """);
        contains(out, "Unknown command: nonsense", "Usage: register", "Usage: login", "Usage: logout",
                "Usage: whoami", "Usage: help", "Usage: exit", "No user selected", "Usage: category",
                "Direction must be income or expense", "Category name must not be empty", "Unknown expense category: Unknown",
                "Unknown income category: Food", "Unknown expense category: Missing", "Invalid amount: nonsense",
                "Amount must be positive", "Usage: expense", "Usage: budget", "Unknown expense category: Salary",
                "Usage: balance", "Usage: history", "Unknown category: Missing", "Usage: transfer", "Insufficient balance",
                "Usage: export", "Usage: import", "Unclosed quote", "Balance: 0", "Goodbye!");
        assertTrue(f.wallets.snapshot(ALICE).transactions().isEmpty());
    }

    static final class MemoryIo implements WalletIoService {
        final Map<Path, Wallet> files = new HashMap<>();

        @Override
        public Wallet read(Path path) {
            var wallet = this.files.get(path);
            if (wallet == null) {
                throw new IllegalArgumentException("Missing snapshot");
            }
            return wallet;
        }

        @Override
        public void write(Path path, Wallet wallet) {
            this.files.put(path, wallet);
        }
    }
}
