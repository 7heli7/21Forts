package com.gurennya.twentyoneforts.core.chunk;

public record ChunkTypeFlags(
        boolean pvp,
        boolean fire,
        boolean explosions,
        boolean triggersCasusBelliOnModify, // true для territorial_claim
        boolean warPrepOnly,                // true для outpost (можно ставить только в 24ч до войны)
        boolean autoUnclaimAfterWar,        // true для outpost
        boolean countsAsSafeShelter,        // true для treasury и outpost (анти-прятки)
        boolean allowContested              // true для territorial_claim
) {
    public static final ChunkTypeFlags WILDERNESS = new ChunkTypeFlags(
            true, true, true, false, false, false, false, false
    );
}