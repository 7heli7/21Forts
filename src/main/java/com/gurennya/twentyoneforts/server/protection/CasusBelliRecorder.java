package com.gurennya.twentyoneforts.server.protection;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

public final class CasusBelliRecorder {

    public enum Action {
        BLOCK_BREAK,
        BLOCK_PLACE
    }

    @FunctionalInterface
    public interface Listener {
        void onModify(ServerLevel level, Player actor, ClaimedChunk claim, BlockPos pos, Action action);
    }

    private static Listener listener = (level, actor, claim, pos, action) ->
            TwentyOneForts.LOGGER.debug(
                    "[CB-DEBUG] {} performed {} on territorial claim {} (owner={}) at {}",
                    actor.getName().getString(), action, claim.chunkKey(), claim.ownerTownId(), pos
            );

    private CasusBelliRecorder() {}

    public static void setListener(Listener newListener) {
        listener = newListener;
    }

    public static void record(ServerLevel level, Player actor, ClaimedChunk claim, BlockPos pos, Action action) {
        if (claim.type().flags().triggersCasusBelliOnModify()) {
            listener.onModify(level, actor, claim, pos, action);
        }
    }
}