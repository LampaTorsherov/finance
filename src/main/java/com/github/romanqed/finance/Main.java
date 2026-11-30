package com.github.romanqed.finance;

import com.github.romanqed.finance.core.model.User;
import com.github.romanqed.finance.core.model.Wallet;
import com.github.romanqed.finance.core.service.StoredStatisticsService;
import com.github.romanqed.finance.core.service.StoredUserService;
import com.github.romanqed.finance.core.service.StoredWalletService;
import com.github.romanqed.finance.infra.ConsoleEventListener;
import com.github.romanqed.finance.infra.DiskWalletService;
import com.github.romanqed.finance.infra.FileStore;
import com.github.romanqed.finance.infra.Pbkdf2PasswordHasher;
import com.github.romanqed.finance.ui.ConsoleApplication;
import com.google.gson.GsonBuilder;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;

public final class Main {
    static void main(String[] args) {
        var clock = Clock.systemUTC();
        var gson = new GsonBuilder()
                .registerTypeAdapter(Instant.class, new InstantTypeAdapter().nullSafe())
                .setPrettyPrinting()
                .create();
        var driver = new GsonFileStoreDriver(gson);
        var base = args.length == 0 ? Path.of("storage") : Path.of(args[0]);
        try (var users = new FileStore<>(User.class, base.resolve("users.json"), driver);
             var wallets = new FileStore<>(Wallet.class, base.resolve("wallets.json"), driver)) {
            var userService = new StoredUserService(clock, users, new Pbkdf2PasswordHasher());
            var statisticsService = new StoredStatisticsService(wallets);
            var walletService = new StoredWalletService(
                    clock,
                    wallets,
                    userService,
                    statisticsService,
                    new ConsoleEventListener()
            );
            var walletIoService = new DiskWalletService(driver);
            var console = new ConsoleApplication(userService, walletService, statisticsService, walletIoService);
            console.run();
        }
    }
}
