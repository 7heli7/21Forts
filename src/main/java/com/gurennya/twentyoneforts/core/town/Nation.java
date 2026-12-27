package com.gurennya.twentyoneforts.core.town;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class Nation {

    private final UUID id;
    private String name;
    private UUID capitalTownId;
    private final Set<UUID> towns = new HashSet<>();
    private final Set<UUID> allies = new HashSet<>();
    private double balance;
    private WarWindow warWindow = WarWindow.SERVER_DEFAULT;
    private boolean lockedForWar;

    public Nation(UUID id, String name, UUID capitalTownId) {
        this.id = id;
        this.name = name;
        this.capitalTownId = capitalTownId;
        this.towns.add(capitalTownId);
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

    public UUID capitalTownId() {
        return capitalTownId;
    }

    public void setCapitalTownId(UUID capitalTownId) {
        this.capitalTownId = capitalTownId;
        this.towns.add(capitalTownId);
    }

    public Set<UUID> towns() {
        return Collections.unmodifiableSet(towns);
    }

    public void addTown(UUID townId) {
        towns.add(townId);
    }

    public void removeTown(UUID townId) {
        towns.remove(townId);
        if (townId.equals(capitalTownId)) {
            capitalTownId = towns.stream().findFirst().orElse(null);
        }
    }

    public Set<UUID> allies() {
        return Collections.unmodifiableSet(allies);
    }

    public boolean isAlly(UUID otherNationId) {
        return allies.contains(otherNationId);
    }

    public void addAlly(UUID otherNationId) {
        if (!otherNationId.equals(id)) {
            allies.add(otherNationId);
        }
    }

    public void removeAlly(UUID otherNationId) {
        allies.remove(otherNationId);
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
        if (capitalTownId != null) {
            tag.putUUID("capital", capitalTownId);
        }
        tag.putDouble("balance", balance);
        tag.putBoolean("lockedForWar", lockedForWar);
        tag.put("warWindow", warWindow.toNbt());

        tag.put("towns", uuidSetToNbt(towns));
        tag.put("allies", uuidSetToNbt(allies));
        return tag;
    }

    public static Nation fromNbt(CompoundTag tag) {
        UUID capital = tag.hasUUID("capital") ? tag.getUUID("capital") : null;
        Nation nation = new Nation(tag.getUUID("id"), tag.getString("name"), capital);
        nation.towns.clear();
        readUuidSet(tag.getList("towns", Tag.TAG_STRING), nation.towns);
        if (capital != null) nation.towns.add(capital);

        readUuidSet(tag.getList("allies", Tag.TAG_STRING), nation.allies);
        nation.balance = tag.getDouble("balance");
        nation.lockedForWar = tag.getBoolean("lockedForWar");
        if (tag.contains("warWindow")) {
            nation.warWindow = WarWindow.fromNbt(tag.getCompound("warWindow"));
        }
        return nation;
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