package com.gurennya.twentyoneforts.server.storage;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.town.WarSubject;
import com.gurennya.twentyoneforts.core.war.CasusBelliEntry;
import com.gurennya.twentyoneforts.core.war.PendingPlayerPenalty;
import com.gurennya.twentyoneforts.core.war.WarPhase;
import com.gurennya.twentyoneforts.core.war.WarRecord;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class WarStorage extends SavedData {

    private static final String DATA_NAME = TwentyOneForts.MODID + "_wars";

    private static final Factory<WarStorage> FACTORY = new Factory<>(
            WarStorage::new,
            WarStorage::load
    );

    private final Map<UUID, WarRecord> wars = new HashMap<>();
    private final List<CasusBelliEntry> casusBelli = new ArrayList<>();
    private final Map<UUID, List<PendingPlayerPenalty>> pendingPenalties = new HashMap<>();
    private final Map<UUID, Long> townJoinBlockedUntil = new HashMap<>();

    public static WarStorage get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public void putWar(WarRecord war) {
        wars.put(war.id(), war);
        setDirty();
    }

    public WarRecord getWar(UUID warId) {
        return wars.get(warId);
    }

    public Collection<WarRecord> allWars() {
        return Collections.unmodifiableCollection(wars.values());
    }

    public List<WarRecord> getOngoingWars() {
        List<WarRecord> result = new ArrayList<>();
        for (WarRecord war : wars.values()) {
            WarPhase p = war.phase();
            if (p == WarPhase.PENDING || p == WarPhase.PREPARATION || p == WarPhase.ACTIVE || p == WarPhase.PAUSED_REVIEW) {
                result.add(war);
            }
        }
        return result;
    }

    public WarRecord findActiveWarForPlayer(UUID playerId) {
        for (WarRecord war : wars.values()) {
            if ((war.phase() == WarPhase.ACTIVE || war.phase() == WarPhase.PAUSED_REVIEW)
                    && war.sideOfPlayer(playerId) != WarRecord.Side.NONE) {
                return war;
            }
        }
        return null;
    }

    public boolean hasOngoingDefense(WarSubject defender) {
        for (WarRecord war : getOngoingWars()) {
            if (war.defender().equals(defender)) {
                return true;
            }
        }
        return false;
    }

    public void addCasusBelli(CasusBelliEntry entry) {
        long now = System.currentTimeMillis();
        casusBelli.removeIf(e -> e.isExpired(now));

        // Простая дедупликация: не плодим сотни записей за один гриф чанков
        boolean exists = casusBelli.stream().anyMatch(e ->
                e.owner().equals(entry.owner())
                        && e.target().equals(entry.target())
                        && e.reason() == entry.reason()
                        && (entry.actorPlayerId() == null || entry.actorPlayerId().equals(e.actorPlayerId()))
        );
        if (!exists) {
            casusBelli.add(entry);
            setDirty();
        }
    }

    public List<CasusBelliEntry> getValidCasusBelliFor(WarSubject owner, long nowMillis) {
        List<CasusBelliEntry> result = new ArrayList<>();
        for (CasusBelliEntry entry : casusBelli) {
            if (!entry.isExpired(nowMillis) && entry.owner().equals(owner)) {
                result.add(entry);
            }
        }
        return result;
    }

    public boolean consumeCasusBelli(UUID entryId) {
        boolean removed = casusBelli.removeIf(e -> e.id().equals(entryId));
        if (removed) setDirty();
        return removed;
    }

    public void queuePenalty(UUID playerId, PendingPlayerPenalty penalty) {
        pendingPenalties.computeIfAbsent(playerId, k -> new ArrayList<>()).add(penalty);
        setDirty();
    }

    public List<PendingPlayerPenalty> takePenalties(UUID playerId) {
        List<PendingPlayerPenalty> taken = pendingPenalties.remove(playerId);
        if (taken != null) {
            setDirty();
            return taken;
        }
        return List.of();
    }

    public void blockTownJoinUntil(UUID playerId, long untilMillis) {
        townJoinBlockedUntil.put(playerId, untilMillis);
        setDirty();
    }

    public boolean isTownJoinBlocked(UUID playerId, long nowMillis) {
        Long until = townJoinBlockedUntil.get(playerId);
        if (until == null) return false;
        if (nowMillis >= until) {
            townJoinBlockedUntil.remove(playerId);
            setDirty();
            return false;
        }
        return true;
    }

    public void markChanged() {
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag warList = new ListTag();
        for (WarRecord war : wars.values()) warList.add(war.toNbt());
        tag.put("wars", warList);

        ListTag cbList = new ListTag();
        for (CasusBelliEntry cb : casusBelli) cbList.add(cb.toNbt());
        tag.put("casusBelli", cbList);

        CompoundTag penaltiesTag = new CompoundTag();
        for (Map.Entry<UUID, List<PendingPlayerPenalty>> entry : pendingPenalties.entrySet()) {
            ListTag list = new ListTag();
            for (PendingPlayerPenalty p : entry.getValue()) list.add(p.toNbt());
            penaltiesTag.put(entry.getKey().toString(), list);
        }
        tag.put("penalties", penaltiesTag);

        CompoundTag bansTag = new CompoundTag();
        for (Map.Entry<UUID, Long> entry : townJoinBlockedUntil.entrySet()) {
            bansTag.putLong(entry.getKey().toString(), entry.getValue());
        }
        tag.put("joinBans", bansTag);
        return tag;
    }

    private static WarStorage load(CompoundTag tag, HolderLookup.Provider registries) {
        WarStorage storage = new WarStorage();

        ListTag warList = tag.getList("wars", Tag.TAG_COMPOUND);
        for (int i = 0; i < warList.size(); i++) {
            WarRecord war = WarRecord.fromNbt(warList.getCompound(i));
            storage.wars.put(war.id(), war);
        }

        ListTag cbList = tag.getList("casusBelli", Tag.TAG_COMPOUND);
        for (int i = 0; i < cbList.size(); i++) {
            storage.casusBelli.add(CasusBelliEntry.fromNbt(cbList.getCompound(i)));
        }

        if (tag.contains("penalties")) {
            CompoundTag penaltiesTag = tag.getCompound("penalties");
            for (String key : penaltiesTag.getAllKeys()) {
                try {
                    UUID pid = UUID.fromString(key);
                    ListTag list = penaltiesTag.getList(key, Tag.TAG_COMPOUND);
                    List<PendingPlayerPenalty> penalties = new ArrayList<>();
                    for (int i = 0; i < list.size(); i++) {
                        penalties.add(PendingPlayerPenalty.fromNbt(list.getCompound(i)));
                    }
                    if (!penalties.isEmpty()) storage.pendingPenalties.put(pid, penalties);
                } catch (IllegalArgumentException ignored) {}
            }
        }

        if (tag.contains("joinBans")) {
            CompoundTag bansTag = tag.getCompound("joinBans");
            for (String key : bansTag.getAllKeys()) {
                try {
                    storage.townJoinBlockedUntil.put(UUID.fromString(key), bansTag.getLong(key));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        return storage;
    }
}