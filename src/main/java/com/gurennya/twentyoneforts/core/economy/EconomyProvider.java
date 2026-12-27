package com.gurennya.twentyoneforts.core.economy;

import java.util.UUID;

public interface EconomyProvider {

    long getBalance(UUID playerId);

    boolean has(UUID playerId, long amount);

    void deposit(UUID playerId, long amount);

    boolean withdraw(UUID playerId, long amount);

    boolean transfer(UUID from, UUID to, long amount);

    /**
     * Списывает процент баланса (0.0 .. 1.0) и возвращает фактически списанную сумму в центах.
     */
    long takePercent(UUID playerId, double percent);
}