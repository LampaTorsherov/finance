package com.github.romanqed.finance.ui;

import com.github.romanqed.finance.core.model.Category;
import com.github.romanqed.finance.core.model.Direction;
import com.github.romanqed.finance.core.model.User;
import com.github.romanqed.finance.core.model.WalletStatistics;
import com.github.romanqed.finance.core.service.StatisticsService;
import com.github.romanqed.finance.core.service.UserService;
import com.github.romanqed.finance.core.service.WalletIoService;
import com.github.romanqed.finance.core.service.WalletService;

import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class ConsoleApplication {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter
            .ofPattern("dd.MM.yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private static final String HELP = """
            Account:
              register <login> <password>
              login <login> <password>
              logout
              whoami

            Categories:
              category create <income|expense> <name>
              category rename <income|expense> <old> <new>
              category list

            Finance:
              income <category> <amount>
              expense <category> <amount>
              budget <category> <amount>
              budget set <category> <amount>
              budget remove <category>
              balance
              stats [category ...]
              history
              transfer <login> <amount>

            Wallet files:
              export <file>
              import <file>   (replaces the current wallet)

            Application:
              help
              exit

            Examples:
              register alice secret
              login alice secret
              category create income Salary
              category create expense "Public transport"
              income Salary 20000
              expense "Public transport" 150.50
              budget "Public transport" 1000
              stats Salary "Public transport"
              export "wallet backup.json"

            Use double quotes for arguments containing spaces.
            Category names are case-sensitive. If income and expense
            categories share a name, stats includes both.
            """;

    private final UserService users;
    private final WalletService wallets;
    private final StatisticsService statistics;
    private final WalletIoService io;
    private User current;

    public ConsoleApplication(UserService users,
                              WalletService wallets,
                              StatisticsService statistics,
                              WalletIoService io) {
        this.users = users;
        this.wallets = wallets;
        this.statistics = statistics;
        this.io = io;
    }

    private static String[] parse(String line) {
        var args = new ArrayList<String>();
        var token = new StringBuilder();
        var quoted = false;
        var started = false;
        for (var i = 0; i < line.length(); ++i) {
            var c = line.charAt(i);
            if (c == '"') {
                quoted = !quoted;
                started = true;
            } else if (Character.isWhitespace(c) && !quoted) {
                if (started) {
                    args.add(token.toString());
                    token.setLength(0);
                    started = false;
                }
            } else {
                token.append(c);
                started = true;
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("Unclosed quote");
        }
        if (started) {
            args.add(token.toString());
        }
        return args.toArray(String[]::new);
    }

    private static void checkArgs(String[] args, int count, String usage) {
        if (args.length != count + 1) {
            throw new IllegalArgumentException("Usage: " + usage);
        }
    }

    private static BigDecimal amount(String value) {
        try {
            var ret = new BigDecimal(value);
            if (ret.signum() <= 0) {
                throw new IllegalArgumentException("Amount must be positive");
            }
            return ret;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid amount: " + value, e);
        }
    }

    private static Direction direction(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "income" -> Direction.INCOME;
            case "expense" -> Direction.EXPENSE;
            default -> throw new IllegalArgumentException("Direction must be income or expense");
        };
    }

    private static String money(BigDecimal value) {
        return value == null ? "-" : value.toPlainString();
    }

    private static void printTable(PrintStream out, String[] header, List<String[]> rows) {
        var widths = new int[header.length];
        for (var i = 0; i < header.length; ++i) {
            widths[i] = header[i].length();
        }
        for (var row : rows) {
            for (var i = 0; i < row.length; ++i) {
                widths[i] = Math.max(widths[i], row[i].length());
            }
        }
        printRow(out, widths, header);
        for (var i = 0; i < widths.length; ++i) {
            if (i != 0) {
                out.print("-+-");
            }
            out.print("-".repeat(widths[i]));
        }
        out.println();
        for (var row : rows) {
            printRow(out, widths, row);
        }
        if (rows.isEmpty()) {
            out.println("No data");
        }
    }

    private static void printRow(PrintStream out, int[] widths, String[] row) {
        for (var i = 0; i < row.length; ++i) {
            if (i != 0) {
                out.print(" | ");
            }
            out.print(row[i]);
            if (i != row.length - 1) {
                out.print(" ".repeat(widths[i] - row[i].length()));
            }
        }
        out.println();
    }

    private String requireUser() {
        if (this.current == null) {
            throw new IllegalStateException("No user selected. Use 'login' first");
        }
        return this.current.login();
    }

    private Category requireCategory(String owner, String name, Direction direction) {
        for (var category : this.wallets.getCategories(owner)) {
            if (category.direction() == direction && category.name().equals(name)) {
                return category;
            }
        }
        throw new IllegalArgumentException("Unknown " + direction.name().toLowerCase(Locale.ROOT)
                + " category: " + name);
    }

    private void register(String[] args, PrintStream out) {
        checkArgs(args, 2, "register <login> <password>");
        var user = this.users.register(args[1], args[2]);
        out.println("User registered: " + user.login());
        out.println("Use 'login' to access your wallet.");
    }

    private void login(String[] args, PrintStream out) {
        checkArgs(args, 2, "login <login> <password>");
        var user = this.users.login(args[1], args[2]);
        this.wallets.load(user.login());
        this.current = user;
        this.printUser(out);
    }

    private void logout(String[] args, PrintStream out) {
        checkArgs(args, 0, "logout");
        this.current = null;
        out.println("User session cleared");
    }

    private void printUser(PrintStream out) {
        if (this.current == null) {
            out.println("No user selected");
            return;
        }
        out.println("Current user: " + this.current.login());
        out.println("Registered: " + DATE_FORMAT.format(this.current.createdAt()));
    }

    private void category(String[] args, PrintStream out) {
        var owner = this.requireUser();
        if (args.length < 2) {
            throw new IllegalArgumentException("Usage: category <create|rename|list> ...");
        }
        switch (args[1]) {
            case "create" -> {
                checkArgs(args, 3, "category create <income|expense> <name>");
                var category = this.wallets.createCategory(owner, args[3], direction(args[2]));
                out.println("Category created: " + category.name());
            }
            case "rename" -> {
                checkArgs(args, 4, "category rename <income|expense> <old> <new>");
                var category = this.requireCategory(owner, args[3], direction(args[2]));
                this.wallets.renameCategory(owner, category.id(), args[4]);
                out.println("Category renamed");
            }
            case "list" -> {
                checkArgs(args, 1, "category list");
                var categories = new ArrayList<Category>();
                this.wallets.getCategories(owner).forEach(categories::add);
                categories.sort(Comparator.comparing(Category::direction).thenComparing(Category::name));
                var rows = new ArrayList<String[]>();
                for (var category : categories) {
                    rows.add(new String[]{category.direction().name(), category.name(), money(category.budget())});
                }
                printTable(out, new String[]{"Direction", "Category", "Budget"}, rows);
            }
            default -> throw new IllegalArgumentException("Unknown category command: " + args[1]);
        }
    }

    private void transaction(String[] args, Direction direction, PrintStream out) {
        checkArgs(args, 2, args[0] + " <category> <amount>");
        var owner = this.requireUser();
        var category = this.requireCategory(owner, args[1], direction);
        var transaction = this.wallets.addTransaction(owner, category.id(), amount(args[2]));
        out.println(direction.name() + " recorded: " + money(transaction.amount()));
    }

    private void budget(String[] args, PrintStream out) {
        var owner = this.requireUser();
        if (args.length == 3 && args[1].equals("remove")) {
            var category = this.requireCategory(owner, args[2], Direction.EXPENSE);
            this.wallets.removeBudget(owner, category.id());
            out.println("Budget removed");
            return;
        }
        var offset = args.length == 4 && args[1].equals("set") ? 1 : 0;
        checkArgs(args, 2 + offset, "budget [set] <category> <amount> | budget remove <category>");
        var category = this.requireCategory(owner, args[1 + offset], Direction.EXPENSE);
        this.wallets.setBudget(owner, category.id(), amount(args[2 + offset]));
        out.println("Budget updated");
    }

    private void balance(String[] args, PrintStream out) {
        checkArgs(args, 0, "balance");
        var owner = this.requireUser();
        out.println("Balance: " + money(this.statistics.calculate(owner).balance()));
    }

    private void stats(String[] args, PrintStream out) {
        var owner = this.requireUser();
        WalletStatistics result;
        if (args.length > 1) {
            var ids = new LinkedHashSet<UUID>();
            var categories = new ArrayList<Category>();
            this.wallets.getCategories(owner).forEach(categories::add);
            for (var i = 1; i < args.length; ++i) {
                var found = false;
                for (var category : categories) {
                    if (category.name().equals(args[i])) {
                        ids.add(category.id());
                        found = true;
                    }
                }
                if (!found) {
                    throw new IllegalArgumentException("Unknown category: " + args[i]);
                }
            }
            result = this.statistics.calculate(owner, ids);
        } else {
            result = this.statistics.calculate(owner);
        }
        var income = new ArrayList<String[]>();
        var expense = new ArrayList<String[]>();
        for (var item : result.categories()) {
            var category = item.category();
            if (category.direction() == Direction.INCOME) {
                income.add(new String[]{category.name(), money(item.total())});
            } else {
                expense.add(new String[]{category.name(), money(item.total()), money(category.budget()),
                        money(item.remaining())});
            }
        }
        out.println("INCOME");
        printTable(out, new String[]{"Category", "Total"}, income);
        out.println();
        out.println("EXPENSES");
        printTable(out, new String[]{"Category", "Spent", "Budget", "Remaining"}, expense);
        out.println();
        out.println("Total income: " + money(result.income()));
        out.println("Total expenses: " + money(result.expense()));
        out.println((args.length == 1 ? "Balance: " : "Selected categories balance: ") + money(result.balance()));
    }

    private void history(String[] args, PrintStream out) {
        checkArgs(args, 0, "history");
        var owner = this.requireUser();
        var categories = new HashMap<UUID, Category>();
        for (var category : this.wallets.getCategories(owner)) {
            categories.put(category.id(), category);
        }
        var rows = new ArrayList<String[]>();
        for (var transaction : this.wallets.getTransactions(owner)) {
            var category = categories.get(transaction.category());
            rows.add(new String[]{DATE_FORMAT.format(transaction.createdAt()), category.direction().name(),
                    category.name(), money(transaction.amount())});
        }
        printTable(out, new String[]{"Date", "Direction", "Category", "Amount"}, rows);
    }

    private void transfer(String[] args, PrintStream out) {
        checkArgs(args, 2, "transfer <login> <amount>");
        var owner = this.requireUser();
        this.wallets.transfer(owner, args[1], amount(args[2]));
        out.println("Transfer completed");
    }

    private void exportWallet(String[] args, PrintStream out) {
        checkArgs(args, 1, "export <file>");
        var owner = this.requireUser();
        this.io.write(Path.of(args[1]), this.wallets.snapshot(owner));
        out.println("Wallet exported");
    }

    private void importWallet(String[] args, PrintStream out) {
        checkArgs(args, 1, "import <file>");
        var owner = this.requireUser();
        var wallet = this.io.read(Path.of(args[1]));
        this.wallets.restore(owner, wallet);
        out.println("Wallet imported");
    }

    private boolean execute(String[] args, PrintStream out) {
        switch (args[0]) {
            case "register" -> this.register(args, out);
            case "login" -> this.login(args, out);
            case "logout" -> this.logout(args, out);
            case "whoami" -> {
                checkArgs(args, 0, "whoami");
                this.printUser(out);
            }
            case "category" -> this.category(args, out);
            case "income" -> this.transaction(args, Direction.INCOME, out);
            case "expense" -> this.transaction(args, Direction.EXPENSE, out);
            case "budget" -> this.budget(args, out);
            case "balance" -> this.balance(args, out);
            case "stats" -> this.stats(args, out);
            case "history" -> this.history(args, out);
            case "transfer" -> this.transfer(args, out);
            case "export" -> this.exportWallet(args, out);
            case "import" -> this.importWallet(args, out);
            case "help" -> {
                checkArgs(args, 0, "help");
                out.print(HELP);
            }
            case "exit" -> {
                checkArgs(args, 0, "exit");
                return false;
            }
            default -> throw new IllegalArgumentException("Unknown command: " + args[0]);
        }
        return true;
    }

    public void run(Scanner scanner, PrintStream out) {
        out.println("Personal Finance");
        out.println("Type 'help' to display available commands.");
        while (true) {
            out.print("> ");
            out.flush();
            if (!scanner.hasNextLine()) {
                break;
            }
            try {
                var args = parse(scanner.nextLine());
                if (args.length != 0 && !this.execute(args, out)) {
                    break;
                }
            } catch (RuntimeException e) {
                out.println("Error: " + e.getMessage());
            }
        }
        out.println("Goodbye!");
    }

    public void run() {
        this.run(new Scanner(System.in), System.out);
    }
}
