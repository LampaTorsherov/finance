package com.github.romanqed.finance.core.service;

import com.github.romanqed.finance.core.model.WalletStatistics;

import java.util.Set;
import java.util.UUID;

public interface StatisticsService {

    WalletStatistics calculate(String owner);

    WalletStatistics calculate(String owner, Set<UUID> categories);
}
