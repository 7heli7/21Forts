package com.gurennya.twentyoneforts.server.town;

import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import com.gurennya.twentyoneforts.core.chunk.Relation;
import com.gurennya.twentyoneforts.core.town.Nation;
import com.gurennya.twentyoneforts.core.town.Town;
import com.gurennya.twentyoneforts.server.protection.RelationResolver;
import com.gurennya.twentyoneforts.server.storage.TownStorage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

public final class TownRelationProvider implements RelationResolver.Provider {

    @Override
    public Relation resolve(ServerLevel level, Player player, ClaimedChunk claim) {
        TownStorage storage = TownStorage.get(level.getServer());
        UUID playerId = player.getUUID();
        Town ownerTown = storage.getTown(claim.ownerTownId());
        if (ownerTown == null) {
            return Relation.OUTSIDER;
        }

        if (ownerTown.isResident(playerId)) {
            return ownerTown.isStaff(playerId) ? Relation.STAFF : Relation.RESIDENT;
        }

        Town playerTown = storage.getTownOfPlayer(playerId);
        if (playerTown != null && ownerTown.nationId() != null && playerTown.nationId() != null) {
            if (ownerTown.nationId().equals(playerTown.nationId())) {
                return Relation.NATION;
            }
            Nation ownerNation = storage.getNation(ownerTown.nationId());
            if (ownerNation != null && ownerNation.isAlly(playerTown.nationId())) {
                return Relation.ALLY;
            }
        }

        return Relation.OUTSIDER;
    }
}