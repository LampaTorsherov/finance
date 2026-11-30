package com.github.romanqed.finance.infra;

import com.github.romanqed.finance.core.model.Wallet;
import com.github.romanqed.finance.core.service.WalletIoService;

import java.nio.file.Path;

public final class DiskWalletService implements WalletIoService {
    private final FileStoreDriver driver;

    public DiskWalletService(FileStoreDriver driver) {
        this.driver = driver;
    }

    @Override
    public Wallet read(Path path) {
        return IoUtil.read(Wallet.class, path, this.driver);
    }

    @Override
    public void write(Path path, Wallet wallet) {
        IoUtil.write(path, wallet, this.driver);
    }
}
