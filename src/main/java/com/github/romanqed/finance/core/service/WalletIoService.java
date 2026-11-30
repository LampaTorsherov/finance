package com.github.romanqed.finance.core.service;

import com.github.romanqed.finance.core.model.Wallet;

import java.nio.file.Path;

public interface WalletIoService {
    Wallet read(Path path);

    void write(Path path, Wallet wallet);
}
