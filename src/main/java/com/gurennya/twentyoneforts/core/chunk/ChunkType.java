package com.gurennya.twentyoneforts.core.chunk;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;

public final class ChunkType {

    private final ResourceLocation id;
    private final int mapColor;
    private final Map<Relation, PermissionSet> defaultPerms;
    private final Set<Relation> editableRelations;
    private final ChunkTypeFlags flags;
    private final double baseUpkeep;
    private final double reserveUpkeep;
    private final DoubleUnaryOperator limitFraction;

    private ChunkType(Builder builder) {
        this.id = Objects.requireNonNull(builder.id, "id");
        this.mapColor = builder.mapColor;
        this.defaultPerms = Collections.unmodifiableMap(new EnumMap<>(builder.defaultPerms));
        this.editableRelations = builder.editableRelations.isEmpty()
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(builder.editableRelations));
        this.flags = Objects.requireNonNull(builder.flags, "flags");
        this.baseUpkeep = builder.baseUpkeep;
        this.reserveUpkeep = builder.reserveUpkeep;
        this.limitFraction = Objects.requireNonNull(builder.limitFraction, "limitFraction");
    }

    public ResourceLocation id() {
        return id;
    }

    public int mapColor() {
        return mapColor;
    }

    public PermissionSet defaultPerms(Relation relation) {
        return defaultPerms.getOrDefault(relation, PermissionSet.NONE);
    }

    public boolean isRelationEditable(Relation relation) {
        return editableRelations.contains(relation);
    }

    public Set<Relation> editableRelations() {
        return editableRelations;
    }

    public ChunkTypeFlags flags() {
        return flags;
    }

    public double baseUpkeep() {
        return baseUpkeep;
    }

    public double reserveUpkeep() {
        return reserveUpkeep;
    }

    /**
     * Допустимая доля чанков этого типа от общего размера города (0.0 .. 1.0).
     */
    public double maxFractionForSize(int totalTownChunks) {
        return Math.max(0.0, Math.min(1.0, limitFraction.applyAsDouble(totalTownChunks)));
    }

    public static Builder builder(ResourceLocation id) {
        return new Builder(id);
    }

    public static DoubleUnaryOperator linearFraction(
            double smallTownChunks, double smallFraction,
            double largeTownChunks, double largeFraction
    ) {
        return size -> {
            if (size <= smallTownChunks) return smallFraction;
            if (size >= largeTownChunks) return largeFraction;
            double t = (size - smallTownChunks) / (largeTownChunks - smallTownChunks);
            return smallFraction + (largeFraction - smallFraction) * t;
        };
    }

    public static final class Builder {
        private final ResourceLocation id;
        private int mapColor = 0xFF888888;
        private final EnumMap<Relation, PermissionSet> defaultPerms = new EnumMap<>(Relation.class);
        private final EnumSet<Relation> editableRelations = EnumSet.noneOf(Relation.class);
        private ChunkTypeFlags flags = ChunkTypeFlags.WILDERNESS;
        private double baseUpkeep = 0.0;
        private double reserveUpkeep = 0.0;
        private DoubleUnaryOperator limitFraction = size -> 1.0;

        private Builder(ResourceLocation id) {
            this.id = id;
            for (Relation r : Relation.values()) {
                defaultPerms.put(r, PermissionSet.NONE);
            }
        }

        public Builder mapColor(int argb) {
            this.mapColor = argb;
            return this;
        }

        public Builder perm(Relation relation, PermissionSet perms) {
            this.defaultPerms.put(relation, Objects.requireNonNull(perms));
            return this;
        }

        public Builder allRelations(PermissionSet perms) {
            for (Relation r : Relation.values()) {
                defaultPerms.put(r, perms);
            }
            return this;
        }

        public Builder editable(Relation... relations) {
            Collections.addAll(this.editableRelations, relations);
            return this;
        }

        public Builder flags(ChunkTypeFlags flags) {
            this.flags = flags;
            return this;
        }

        public Builder upkeep(double baseUpkeep, double reserveUpkeep) {
            this.baseUpkeep = baseUpkeep;
            this.reserveUpkeep = reserveUpkeep;
            return this;
        }

        public Builder limitFraction(DoubleUnaryOperator operator) {
            this.limitFraction = operator;
            return this;
        }

        public ChunkType build() {
            return new ChunkType(this);
        }
    }
}