package com.gurennya.twentyoneforts.server.economy;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.economy.EconomyAmounts;
import com.gurennya.twentyoneforts.core.economy.EconomyProvider;
import com.gurennya.twentyoneforts.server.storage.PlayerEconomyStorage;
import com.gurennya.twentyoneforts.server.war.WarService;
import net.minecraft.server.MinecraftServer;

import java.util.function.Function;

public final class EconomyService {

    private static Function<MinecraftServer, EconomyProvider> factory = PlayerEconomyStorage::get;

    private EconomyService() {}

    /**
     * Позволяет подменить встроенную экономику адаптером любого внешнего NeoForge-мода.
     */
    public static void setFactory(Function<MinecraftServer, EconomyProvider> customFactory) {
        factory = customFactory;
    }

    public static EconomyProvider get(MinecraftServer server) {
        return factory.apply(server);
    }

    public static void installWarBridge() {
        WarService.setPlayerBalanceBridge((server, playerId, percent) -> {
            long taken = get(server).takePercent(playerId, percent);
            TwentyOneForts.LOGGER.info(
                    "War penalty deducted {} ({}%) from player {}",
                    EconomyAmounts.format(taken), percent * 100.0, playerId
            );
        });
    }
}