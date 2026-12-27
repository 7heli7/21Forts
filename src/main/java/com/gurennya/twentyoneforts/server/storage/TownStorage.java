package com.gurennya.twentyoneforts.server.storage;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import com.gurennya.twentyoneforts.core.town.Nation;
import com.gurennya.twentyoneforts.core.town.Town;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class TownStorage extends SavedData {

    private static final String DATA_NAME = TwentyOneForts.MODID + "_towns";

    private static final Factory<TownStorage> FACTORY = new Factory<>(
            TownStorage::new,
            TownStorage::load
    );

    @FunctionalInterface
    public interface TownUnclaimHandler {
        void onTownDisbanded(MinecraftServer server, UUID townId);
    }

    // Временный обработчик (синхронный unclaim). В Шаге 3 заменим на tick-budgeted очередь!
    private static TownUnclaimHandler unclaimHandler = (server, townId) -> {
        for (ServerLevel level : server.getAllLevels()) {
            ChunkClaimStorage claims = ChunkClaimStorage.get(level);
            for (ClaimedChunk claim : claims.getClaimsByTown(townId)) {
                claims.removeClaim(claim.chunkKey());
            }
        }
    };

    private final Map<UUID, Town> towns = new HashMap<>();
    private final Map<UUID, Nation> nations = new HashMap<>();
    private final Map<UUID, UUID> playerToTown = new HashMap<>();

    public static void setUnclaimHandler(TownUnclaimHandler handler) {
        unclaimHandler = handler;
    }

    public static TownStorage get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public Town getTown(UUID townId) {
        return townId != null ? towns.get(townId) : null;
    }

    public Town getTownByName(String name) {
        for (Town town : towns.values()) {
            if (town.name().equalsIgnoreCase(name)) return town;
        }
        return null;
    }

    public Town getTownOfPlayer(UUID playerId) {
        UUID townId = playerToTown.get(playerId);
        return townId != null ? towns.get(townId) : null;
    }

    public Collection<Town> allTowns() {
        return Collections.unmodifiableCollection(towns.values());
    }

    public Nation getNation(UUID nationId) {
        return nationId != null ? nations.get(nationId) : null;
    }

    public Nation getNationByName(String name) {
        for (Nation nation : nations.values()) {
            if (nation.name().equalsIgnoreCase(name)) return nation;
        }
        return null;
    }

    public Collection<Nation> allNations() {
        return Collections.unmodifiableCollection(nations.values());
    }

    public Town createTown(String name, UUID mayorId) {
        if (playerToTown.containsKey(mayorId) || getTownByName(name) != null) {
            return null;
        }
        Town town = new Town(UUID.randomUUID(), name, mayorId);
        towns.put(town.id(), town);
        playerToTown.put(mayorId, town.id());
        setDirty();
        return town;
    }

    public boolean addResident(UUID townId, UUID playerId) {
        Town town = towns.get(townId);
        if (town == null || playerToTown.containsKey(playerId)) {
            return false;
        }
        town.addResident(playerId);
        playerToTown.put(playerId, townId);
        setDirty();
        return true;
    }

    public boolean removeResident(UUID townId, UUID playerId) {
        Town town = towns.get(townId);
        if (town == null || !town.removeResident(playerId)) {
            return false;
        }
        playerToTown.remove(playerId);
        setDirty();
        return true;
    }

    public Nation createNation(String name, UUID capitalTownId) {
        Town capital = towns.get(capitalTownId);
        if (capital == null || capital.nationId() != null || getNationByName(name) != null) {
            return null;
        }
        Nation nation = new Nation(UUID.randomUUID(), name, capitalTownId);
        nations.put(nation.id(), nation);
        capital.setNationId(nation.id());
        setDirty();
        return nation;
    }

    public void removeTownFromNation(UUID townId) {
        Town town = towns.get(townId);
        if (town == null || town.nationId() == null) return;

        Nation nation = nations.get(town.nationId());
        town.setNationId(null);
        if (nation != null) {
            nation.removeTown(townId);
            if (nation.towns().isEmpty()) {
                nations.remove(nation.id());
                // Убираем ссылки на удалённую нацию из списков союзников
                for (Nation other : nations.values()) {
                    other.removeAlly(nation.id());
                }
            }
        }
        setDirty();
    }

    /**
     * Передача города новому мэру (и при необходимости новой нации).
     * Используется системой ультиматумов и административными командами.
     */
    public boolean transferTown(UUID townId, UUID newMayorId, UUID newNationId, boolean kickOldResidents) {
        Town town = towns.get(townId);
        if (town == null) return false;

        // Если новый мэр состоит в другом городе — не ломаем индекс молча
        UUID existingTownOfNewMayor = playerToTown.get(newMayorId);
        if (existingTownOfNewMayor != null && !existingTownOfNewMayor.equals(townId)) {
            return false;
        }

        // Отвязываем от старой нации (с автопереносом столицы или удалением пустой нации)
        removeTownFromNation(townId);

        if (kickOldResidents) {
            for (UUID oldRes : town.residents()) {
                if (!oldRes.equals(newMayorId)) {
                    playerToTown.remove(oldRes);
                }
            }
            town.setMayorId(newMayorId);
            town.clearNonMayorResidents();
        } else {
            town.clearComayors();
            town.setMayorId(newMayorId);
        }
        playerToTown.put(newMayorId, townId);

        if (newNationId != null) {
            Nation targetNation = nations.get(newNationId);
            if (targetNation != null) {
                targetNation.addTown(townId);
                town.setNationId(newNationId);
            }
        }

        setDirty();
        return true;
    }

    /**
     * Полное удаление города с вызовом отложенного/порционного unclaim.
     */
    public boolean disbandTown(MinecraftServer server, UUID townId) {
        Town town = towns.remove(townId);
        if (town == null) return false;

        removeTownFromNation(townId);
        for (UUID resident : town.residents()) {
            playerToTown.remove(resident);
        }
        setDirty();

        unclaimHandler.onTownDisbanded(server, townId);
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag townList = new ListTag();
        for (Town town : towns.values()) {
            townList.add(town.toNbt());
        }
        tag.put("towns", townList);

        ListTag nationList = new ListTag();
        for (Nation nation : nations.values()) {
            nationList.add(nation.toNbt());
        }
        tag.put("nations", nationList);
        return tag;
    }

    private static TownStorage load(CompoundTag tag, HolderLookup.Provider registries) {
        TownStorage storage = new TownStorage();

        ListTag townList = tag.getList("towns", Tag.TAG_COMPOUND);
        for (int i = 0; i < townList.size(); i++) {
            Town town = Town.fromNbt(townList.getCompound(i));
            storage.towns.put(town.id(), town);
            for (UUID resident : town.residents()) {
                storage.playerToTown.put(resident, town.id());
            }
        }

        ListTag nationList = tag.getList("nations", Tag.TAG_COMPOUND);
        for (int i = 0; i < nationList.size(); i++) {
            Nation nation = Nation.fromNbt(nationList.getCompound(i));
            storage.nations.put(nation.id(), nation);
        }
        return storage;
    }
}