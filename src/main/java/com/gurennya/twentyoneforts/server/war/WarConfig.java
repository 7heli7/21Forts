package com.gurennya.twentyoneforts.server.war;

import java.util.concurrent.TimeUnit;

public final class WarConfig {

    private WarConfig() {}

    // Длительности фаз
    public static final long ULTIMATUM_TTL_MS = TimeUnit.HOURS.toMillis(48);
    public static final long PREPARATION_DURATION_MS = TimeUnit.HOURS.toMillis(24);
    public static final long ACTIVE_MAX_DURATION_MS = TimeUnit.HOURS.toMillis(2);
    public static final long CASUS_BELLI_TTL_MS = TimeUnit.HOURS.toMillis(48);
    public static final long TOWN_JOIN_BAN_MS = TimeUnit.HOURS.toMillis(48);
    public static final long WINNER_OUTPOST_CLEANUP_MS = TimeUnit.HOURS.toMillis(1);

    // Счётчик жизней и балансировка
    public static final int LIVES_PER_PLAYER = 3;
    public static final double SMALLER_TEAM_MAX_FRACTION_OF_LARGER = 0.50;

    // Анти-прятки и защита от затягивания
    public static final long COMBAT_TAG_MS = TimeUnit.SECONDS.toMillis(25);
    public static final int MAX_SHELTER_SECONDS = 180; // 3 минуты в treasury/outpost
    public static final long NO_COMBAT_OVERTIME_MS = TimeUnit.MINUTES.toMillis(15);
    public static final long FINAL_OPEN_PVP_WINDOW_MS = TimeUnit.MINUTES.toMillis(30);
    public static final long OFFLINE_FORFEIT_MS = TimeUnit.MINUTES.toMillis(15);

    // Штрафы проигравшему игроку-одиночке
    public static final double SOLO_LOSS_MONEY_PERCENT = 0.80;
    public static final double SOLO_LOSS_CLEAR_INV_CHANCE = 0.50;
}