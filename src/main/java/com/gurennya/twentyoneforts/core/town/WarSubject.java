package com.gurennya.twentyoneforts.core.town;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

public sealed interface WarSubject
        permits WarSubject.PlayerSubject, WarSubject.TownSubject, WarSubject.NationSubject {

    UUID id();
    String kind();

    default CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("kind", kind());
        tag.putUUID("id", id());
        return tag;
    }

    static WarSubject fromNbt(CompoundTag tag) {
        String kind = tag.getString("kind");
        UUID id = tag.getUUID("id");
        return switch (kind) {
            case "player" -> new PlayerSubject(id);
            case "town" -> new TownSubject(id);
            case "nation" -> new NationSubject(id);
            default -> throw new IllegalArgumentException("Unknown WarSubject kind: " + kind);
        };
    }

    record PlayerSubject(UUID id) implements WarSubject {
        @Override
        public String kind() {
            return "player";
        }
    }

    record TownSubject(UUID id) implements WarSubject {
        @Override
        public String kind() {
            return "town";
        }
    }

    record NationSubject(UUID id) implements WarSubject {
        @Override
        public String kind() {
            return "nation";
        }
    }
}