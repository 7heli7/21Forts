package com.gurennya.twentyoneforts.core.war;

import com.gurennya.twentyoneforts.core.town.WarSubject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class WarRecord {

    public enum Side {
        NONE,
        ATTACKER,
        DEFENDER
    }

    private final UUID id;
    private final WarSubject attacker;
    private final WarSubject defender;
    private final UltimatumDemand demand;

    private WarPhase phase = WarPhase.PENDING;
    private WarPhase phaseBeforePause;
    private long pauseRemainingMillis;

    private final long createdAtMillis;
    private long phaseDeadlineMillis;
    private long lastCombatMillis;

    private boolean attackerReadyToSkip;
    private boolean defenderReadyToSkip;

    private final Set<UUID> attackerParticipants = new HashSet<>();
    private final Set<UUID> defenderParticipants = new HashSet<>();

    private int attackerLives;
    private int defenderLives;
    private int attackerMaxLives;
    private int defenderMaxLives;

    private ResourceLocation attackerOutpostDim;
    private Long attackerOutpostChunk;
    private ResourceLocation defenderOutpostDim;
    private Long defenderOutpostChunk;

    private Side winner = Side.NONE;
    private final List<WarDeathRecord> deathLog = new ArrayList<>();

    public WarRecord(UUID id, WarSubject attacker, WarSubject defender, UltimatumDemand demand,
                     long createdAtMillis, long pendingDeadlineMillis) {
        this.id = id;
        this.attacker = attacker;
        this.defender = defender;
        this.demand = demand;
        this.createdAtMillis = createdAtMillis;
        this.phaseDeadlineMillis = pendingDeadlineMillis;
    }

    public UUID id() { return id; }
    public WarSubject attacker() { return attacker; }
    public WarSubject defender() { return defender; }
    public UltimatumDemand demand() { return demand; }
    public WarPhase phase() { return phase; }
    public void setPhase(WarPhase phase) { this.phase = phase; }
    public long createdAtMillis() { return createdAtMillis; }
    public long phaseDeadlineMillis() { return phaseDeadlineMillis; }
    public void setPhaseDeadlineMillis(long deadlineMillis) { this.phaseDeadlineMillis = deadlineMillis; }
    public long lastCombatMillis() { return lastCombatMillis; }
    public void markCombat(long nowMillis) { this.lastCombatMillis = nowMillis; }

    public boolean isAttackerReadyToSkip() { return attackerReadyToSkip; }
    public boolean isDefenderReadyToSkip() { return defenderReadyToSkip; }
    public void setAttackerReadyToSkip(boolean ready) { this.attackerReadyToSkip = ready; }
    public void setDefenderReadyToSkip(boolean ready) { this.defenderReadyToSkip = ready; }

    public Set<UUID> attackerParticipants() { return Collections.unmodifiableSet(attackerParticipants); }
    public Set<UUID> defenderParticipants() { return Collections.unmodifiableSet(defenderParticipants); }

    public Side sideOfPlayer(UUID playerId) {
        if (attackerParticipants.contains(playerId)) return Side.ATTACKER;
        if (defenderParticipants.contains(playerId)) return Side.DEFENDER;
        return Side.NONE;
    }

    public boolean registerParticipant(Side side, UUID playerId) {
        if (side == Side.NONE) return false;
        if (attackerParticipants.contains(playerId) || defenderParticipants.contains(playerId)) {
            return false;
        }
        return (side == Side.ATTACKER ? attackerParticipants : defenderParticipants).add(playerId);
    }

    public int attackerLives() { return attackerLives; }
    public int defenderLives() { return defenderLives; }
    public int attackerMaxLives() { return attackerMaxLives; }
    public int defenderMaxLives() { return defenderMaxLives; }

    public void setLives(Side side, int lives) {
        if (side == Side.ATTACKER) {
            this.attackerLives = Math.max(0, lives);
            this.attackerMaxLives = Math.max(this.attackerMaxLives, this.attackerLives);
        } else if (side == Side.DEFENDER) {
            this.defenderLives = Math.max(0, lives);
            this.defenderMaxLives = Math.max(this.defenderMaxLives, this.defenderLives);
        }
    }

    public int decrementLife(Side side) {
        if (side == Side.ATTACKER) {
            attackerLives = Math.max(0, attackerLives - 1);
            return attackerLives;
        } else if (side == Side.DEFENDER) {
            defenderLives = Math.max(0, defenderLives - 1);
            return defenderLives;
        }
        return 0;
    }

    /**
     * Пересчитывает счётчики жизней с частичной балансировкой:
     * меньшая команда усиливается не более чем до maxFractionOfLarger (напр. 0.50) от большей команды.
     */
    public void recomputeLifeCounters(int livesPerPlayer, double maxFractionOfLarger) {
        int attBase = Math.max(1, attackerParticipants.size()) * livesPerPlayer;
        int defBase = Math.max(1, defenderParticipants.size()) * livesPerPlayer;

        if (attBase < defBase) {
            int maxBoosted = (int) Math.ceil(defBase * maxFractionOfLarger);
            attBase = Math.max(attBase, Math.min(defBase, maxBoosted));
        } else if (defBase < attBase) {
            int maxBoosted = (int) Math.ceil(attBase * maxFractionOfLarger);
            defBase = Math.max(defBase, Math.min(attBase, maxBoosted));
        }

        this.attackerMaxLives = attBase;
        this.attackerLives = attBase;
        this.defenderMaxLives = defBase;
        this.defenderLives = defBase;
    }

    public void pauseForReview(long nowMillis) {
        if (phase == WarPhase.PAUSED_REVIEW || phase == WarPhase.RESOLVED || phase == WarPhase.CANCELLED || phase == WarPhase.WITHDRAWN) {
            return;
        }
        this.phaseBeforePause = this.phase;
        this.pauseRemainingMillis = Math.max(0L, this.phaseDeadlineMillis - nowMillis);
        this.phase = WarPhase.PAUSED_REVIEW;
    }

    public void resumeFromReview(long nowMillis) {
        if (phase != WarPhase.PAUSED_REVIEW || phaseBeforePause == null) {
            return;
        }
        this.phase = this.phaseBeforePause;
        this.phaseDeadlineMillis = nowMillis + this.pauseRemainingMillis;
        this.phaseBeforePause = null;
        this.pauseRemainingMillis = 0L;
    }

    public ResourceLocation outpostDim(Side side) {
        return side == Side.ATTACKER ? attackerOutpostDim : defenderOutpostDim;
    }

    public Long outpostChunk(Side side) {
        return side == Side.ATTACKER ? attackerOutpostChunk : defenderOutpostChunk;
    }

    public void setOutpost(Side side, ResourceLocation dimId, long chunkKey) {
        if (side == Side.ATTACKER) {
            this.attackerOutpostDim = dimId;
            this.attackerOutpostChunk = chunkKey;
        } else if (side == Side.DEFENDER) {
            this.defenderOutpostDim = dimId;
            this.defenderOutpostChunk = chunkKey;
        }
    }

    public void clearOutpost(Side side) {
        if (side == Side.ATTACKER) {
            this.attackerOutpostDim = null;
            this.attackerOutpostChunk = null;
        } else if (side == Side.DEFENDER) {
            this.defenderOutpostDim = null;
            this.defenderOutpostChunk = null;
        }
    }

    public Side winner() { return winner; }
    public void setWinner(Side winner) { this.winner = winner; }

    public List<WarDeathRecord> deathLog() { return Collections.unmodifiableList(deathLog); }
    public void addDeathRecord(WarDeathRecord record) { deathLog.add(record); }

    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.put("attacker", attacker.toNbt());
        t.put("defender", defender.toNbt());
        t.put("demand", demand.toNbt());

        t.putString("phase", phase.name());
        if (phaseBeforePause != null) {
            t.putString("phaseBeforePause", phaseBeforePause.name());
        }
        t.putLong("pauseRem", pauseRemainingMillis);
        t.putLong("createdAt", createdAtMillis);
        t.putLong("deadline", phaseDeadlineMillis);
        t.putLong("lastCombat", lastCombatMillis);

        t.putBoolean("attSkip", attackerReadyToSkip);
        t.putBoolean("defSkip", defenderReadyToSkip);

        t.put("attPlayers", uuidSetToNbt(attackerParticipants));
        t.put("defPlayers", uuidSetToNbt(defenderParticipants));

        t.putInt("attLives", attackerLives);
        t.putInt("defLives", defenderLives);
        t.putInt("attMaxLives", attackerMaxLives);
        t.putInt("defMaxLives", defenderMaxLives);

        if (attackerOutpostDim != null && attackerOutpostChunk != null) {
            t.putString("attOutpostDim", attackerOutpostDim.toString());
            t.putLong("attOutpostChunk", attackerOutpostChunk);
        }
        if (defenderOutpostDim != null && defenderOutpostChunk != null) {
            t.putString("defOutpostDim", defenderOutpostDim.toString());
            t.putLong("defOutpostChunk", defenderOutpostChunk);
        }

        t.putString("winner", winner.name());

        ListTag deaths = new ListTag();
        for (WarDeathRecord rec : deathLog) {
            deaths.add(rec.toNbt());
        }
        t.put("deaths", deaths);
        return t;
    }

    public static WarRecord fromNbt(CompoundTag t) {
        WarRecord war = new WarRecord(
                t.getUUID("id"),
                WarSubject.fromNbt(t.getCompound("attacker")),
                WarSubject.fromNbt(t.getCompound("defender")),
                UltimatumDemand.fromNbt(t.getCompound("demand")),
                t.getLong("createdAt"),
                t.getLong("deadline")
        );
        war.phase = WarPhase.valueOf(t.getString("phase"));
        if (t.contains("phaseBeforePause")) {
            war.phaseBeforePause = WarPhase.valueOf(t.getString("phaseBeforePause"));
        }
        war.pauseRemainingMillis = t.getLong("pauseRem");
        war.lastCombatMillis = t.getLong("lastCombat");
        war.attackerReadyToSkip = t.getBoolean("attSkip");
        war.defenderReadyToSkip = t.getBoolean("defSkip");

        readUuidSet(t.getList("attPlayers", Tag.TAG_STRING), war.attackerParticipants);
        readUuidSet(t.getList("defPlayers", Tag.TAG_STRING), war.defenderParticipants);

        war.attackerLives = t.getInt("attLives");
        war.defenderLives = t.getInt("defLives");
        war.attackerMaxLives = t.getInt("attMaxLives");
        war.defenderMaxLives = t.getInt("defMaxLives");

        if (t.contains("attOutpostDim")) {
            war.attackerOutpostDim = ResourceLocation.tryParse(t.getString("attOutpostDim"));
            war.attackerOutpostChunk = t.getLong("attOutpostChunk");
        }
        if (t.contains("defOutpostDim")) {
            war.defenderOutpostDim = ResourceLocation.tryParse(t.getString("defOutpostDim"));
            war.defenderOutpostChunk = t.getLong("defOutpostChunk");
        }

        if (t.contains("winner")) {
            war.winner = Side.valueOf(t.getString("winner"));
        }

        ListTag deaths = t.getList("deaths", Tag.TAG_COMPOUND);
        for (int i = 0; i < deaths.size(); i++) {
            war.deathLog.add(WarDeathRecord.fromNbt(deaths.getCompound(i)));
        }
        return war;
    }

    private static ListTag uuidSetToNbt(Set<UUID> set) {
        ListTag list = new ListTag();
        for (UUID uuid : set) list.add(StringTag.valueOf(uuid.toString()));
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