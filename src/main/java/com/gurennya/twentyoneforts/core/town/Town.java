package com.gurennya.twentyoneforts.core.town;

import com.gurennya.twentyoneforts.core.chunk.ChunkQuota;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Town {

    private final UUID id;
    private String name;
    private UUID mayorId;
    private final Set<UUID> comayors = new HashSet<>();
    private final Set<UUID> residents = new HashSet<>();
    private UUID nationId;
    private double balance;
    private final ChunkQuota chunkQuota = new ChunkQuota();
    private WarWindow warWindow = WarWindow.SERVER_DEFAULT;
    private boolean lockedForWar;

    public Town(UUID id, String name, UUID mayorId) {
        this.id = id;
        this.name = name;
        this.mayorId = mayorId;
        this.residents.add(mayorId);
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public UUID mayorId() {
        return mayorId;
    }

    public void setMayorId(UUID mayorId) {
        this.mayorId = mayorId;
        this.residents.add(mayorId);
        this.comayors.remove(mayorId);
    }

    public boolean isStaff(UUID playerId) {
        return mayorId.equals(playerId) || comayors.contains(playerId);
    }

    public boolean isResident(UUID playerId) {
        return residents.contains(playerId);
    }

    public Set<UUID> residents() {
        return Collections.unmodifiableSet(residents);
    }

    public Set<UUID> comayors() {
        return Collections.unmodifiableSet(comayors);
    }

    public void addResident(UUID playerId) {
        residents.add(playerId);
    }

    public boolean removeResident(UUID playerId) {
        if (mayorId.equals(playerId)) return false;
        comayors.remove(playerId);
        return residents.remove(playerId);
    }

    public void clearNonMayorResidents() {
        comayors.clear();
        residents.removeIf(uuid -> !uuid.equals(mayorId));
    }

    public void promoteComayor(UUID playerId) {
        if (residents.contains(playerId) && !mayorId.equals(playerId)) {
            comayors.add(playerId);
        }
    }

    public void demoteComayor(UUID playerId) {
        comayors.remove(playerId);
    }

    public void clearComayors() {
        comayors.clear();
    }

    public UUID nationId() {
        return nationId;
    }

    public void setNationId(UUID nationId) {
        this.nationId = nationId;
    }

    public double balance() {
        return balance;
    }

    public void deposit(double amount) {
        if (amount > 0) this.balance += amount;
    }

    public boolean withdraw(double amount) {
        if (amount <= 0 || balance < amount) return false;
        balance -= amount;
        return true;
    }

    public double drainBalance() {
        double taken = balance;
        balance = 0.0;
        return taken;
    }

    public ChunkQuota chunkQuota() {
        return chunkQuota;
    }

    public WarWindow warWindow() {
        return warWindow;
    }

    public void setWarWindow(WarWindow warWindow) {
        this.warWindow = warWindow;
    }

    public boolean isLockedForWar() {
        return lockedForWar;
    }

    public void setLockedForWar(boolean lockedForWar) {
        this.lockedForWar = lockedForWar;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("name", name);
        tag.putUUID("mayor", mayorId);
        if (nationId != null) {
            tag.putUUID("nation", nationId);
        }
        tag.putDouble("balance", balance);
        tag.putBoolean("lockedForWar", lockedForWar);
        tag.put("warWindow", warWindow.toNbt());

        tag.put("residents", uuidSetToNbt(residents));
        tag.put("comayors", uuidSetToNbt(comayors));

        CompoundTag quotaTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, Integer> entry : chunkQuota.allPurchased().entrySet()) {
            quotaTag.putInt(entry.getKey().toString(), entry.getValue());
        }
        tag.put("quota", quotaTag);
        return tag;
    }

    public static Town fromNbt(CompoundTag tag) {
        Town town = new Town(tag.getUUID("id"), tag.getString("name"), tag.getUUID("mayor"));
        if (tag.hasUUID("nation")) {
            town.nationId = tag.getUUID("nation");
        }
        town.balance = tag.getDouble("balance");
        town.lockedForWar = tag.getBoolean("lockedForWar");
        if (tag.contains("warWindow")) {
            town.warWindow = WarWindow.fromNbt(tag.getCompound("warWindow"));
        }

        town.residents.clear();
        readUuidSet(tag.getList("residents", Tag.TAG_STRING), town.residents);
        town.residents.add(town.mayorId);

        readUuidSet(tag.getList("comayors", Tag.TAG_STRING), town.comayors);
        town.comayors.retainAll(town.residents);
        town.comayors.remove(town.mayorId);

        if (tag.contains("quota")) {
            CompoundTag quotaTag = tag.getCompound("quota");
            for (String key : quotaTag.getAllKeys()) {
                ResourceLocation typeId = ResourceLocation.tryParse(key);
                if (typeId != null) {
                    town.chunkQuota.setPurchased(typeId, quotaTag.getInt(key));
                }
            }
        }
        return town;
    }

    private static ListTag uuidSetToNbt(Set<UUID> set) {
        ListTag list = new ListTag();
        for (UUID uuid : set) {
            list.add(StringTag.valueOf(uuid.toString()));
        }
        return list;
    }

    private static void readUuidSet(ListTag list, Set<UUID> target) {
        for (int i = 0; i < list.size(); i++) {
            try {
                target.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {}
        }
    }
}