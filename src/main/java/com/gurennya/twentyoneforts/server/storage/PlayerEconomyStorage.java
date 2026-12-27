package com.gurennya.twentyoneforts.server.storage;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.economy.EconomyProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PlayerEconomyStorage extends SavedData implements EconomyProvider {

    private static final String DATA_NAME = TwentyOneForts.MODID + "_economy";
    // Стартовый баланс для нового игрока (100.00 монет; поставьте 0L если нужен старт с нуля)
    public static final long DEFAULT_STARTING_BALANCE = 10_000L;

    private static final Factory<PlayerEconomyStorage> FACTORY = new Factory<>(
            PlayerEconomyStorage::new,
            PlayerEconomyStorage::load
    );

    private final Map<UUID, Long> balances = new HashMap<>();

    public static PlayerEconomyStorage get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    @Override
    public long getBalance(UUID playerId) {
        return balances.getOrDefault(playerId, DEFAULT_STARTING_BALANCE);
    }

    public void setBalance(UUID playerId, long amount) {
        balances.put(playerId, Math.max(0L, amount));
        setDirty();
    }

    @Override
    public boolean has(UUID playerId, long amount) {
        return amount >= 0L && getBalance(playerId) >= amount;
    }

    @Override
    public void deposit(UUID playerId, long amount) {
        if (amount <= 0L) return;
        long current = getBalance(playerId);
        // Защита от переполнения long
        long next = (Long.MAX_VALUE - current < amount) ? Long.MAX_VALUE : current + amount;
        balances.put(playerId, next);
        setDirty();
    }

    @Override
    public boolean withdraw(UUID playerId, long amount) {
        if (amount <= 0L) return false;
        long current = getBalance(playerId);
        if (current < amount) return false;
        balances.put(playerId, current - amount);
        setDirty();
        return true;
    }

    @Override
    public boolean transfer(UUID from, UUID to, long amount) {
        if (amount <= 0L || from.equals(to)) return false;
        if (!withdraw(from, amount)) return false;
        deposit(to, amount);
        return true;
    }

    @Override
    public long takePercent(UUID playerId, double percent) {
        double clamped = Math.max(0.0, Math.min(1.0, percent));
        long current = getBalance(playerId);
        long taken = Math.round(current * clamped);
        if (taken > 0L) {
            balances.put(playerId, current - taken);
            setDirty();
        }
        return taken;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag mapTag = new CompoundTag();
        for (Map.Entry<UUID, Long> entry : balances.entrySet()) {
            mapTag.putLong(entry.getKey().toString(), entry.getValue());
        }
        tag.put("balances", mapTag);
        return tag;
    }

    private static PlayerEconomyStorage load(CompoundTag tag, HolderLookup.Provider registries) {
        PlayerEconomyStorage storage = new PlayerEconomyStorage();
        if (tag.contains("balances")) {
            CompoundTag mapTag = tag.getCompound("balances");
            for (String key : mapTag.getAllKeys()) {
                try {
                    storage.balances.put(UUID.fromString(key), Math.max(0L, mapTag.getLong(key)));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        return storage;
    }
}