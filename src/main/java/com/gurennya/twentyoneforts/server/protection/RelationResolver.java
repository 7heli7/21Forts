package com.gurennya.twentyoneforts.server.protection;

import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import com.gurennya.twentyoneforts.core.chunk.Relation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

public final class RelationResolver {

    @FunctionalInterface
    public interface Provider {
        Relation resolve(ServerLevel level, Player player, ClaimedChunk claim);
    }

    // Временная заглушка для тестов: владельцем тестового чанка считается UUID игрока, который его заклеймил
    private static Provider provider = (level, player, claim) ->
            player.getUUID().equals(claim.ownerTownId()) ? Relation.STAFF : Relation.OUTSIDER;

    private RelationResolver() {}

    public static void setProvider(Provider newProvider) {
        provider = newProvider;
    }

    public static Relation resolve(ServerLevel level, Player player, ClaimedChunk claim) {
        return provider.resolve(level, player, claim);
    }
}