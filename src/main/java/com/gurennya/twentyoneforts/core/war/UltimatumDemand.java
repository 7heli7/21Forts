package com.gurennya.twentyoneforts.core.war;

import com.gurennya.twentyoneforts.core.town.WarSubject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

public sealed interface UltimatumDemand
        permits UltimatumDemand.PayAmount,
        UltimatumDemand.TransferTown,
        UltimatumDemand.KickPlayer,
        UltimatumDemand.KickTownFromNation,
        UltimatumDemand.UnclaimChunk,
        UltimatumDemand.DisbandTown,
        UltimatumDemand.DisbandNation,
        UltimatumDemand.RenameSubject {

    String kind();
    CompoundTag toNbt();

    static UltimatumDemand fromNbt(CompoundTag tag) {
        return switch (tag.getString("kind")) {
            case "pay_amount" -> new PayAmount(tag.getDouble("amount"));
            case "transfer_town" -> new TransferTown(
                    tag.getUUID("townId"),
                    tag.hasUUID("newMayorId") ? tag.getUUID("newMayorId") : null,
                    tag.hasUUID("newNationId") ? tag.getUUID("newNationId") : null
            );
            case "kick_player" -> new KickPlayer(tag.getUUID("playerId"), WarSubject.fromNbt(tag.getCompound("from")));
            case "kick_town_from_nation" -> new KickTownFromNation(tag.getUUID("townId"));
            case "unclaim_chunk" -> new UnclaimChunk(
                    ResourceLocation.parse(tag.getString("dim")),
                    tag.getLong("chunkKey")
            );
            case "disband_town" -> new DisbandTown(tag.getUUID("townId"));
            case "disband_nation" -> new DisbandNation(tag.getUUID("nationId"));
            case "rename_subject" -> new RenameSubject(
                    WarSubject.fromNbt(tag.getCompound("subject")),
                    tag.getString("newName")
            );
            default -> throw new IllegalArgumentException("Unknown demand kind: " + tag.getString("kind"));
        };
    }

    record PayAmount(double amount) implements UltimatumDemand {
        @Override public String kind() { return "pay_amount"; }
        @Override public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind());
            t.putDouble("amount", amount);
            return t;
        }
    }

    record TransferTown(UUID townId, UUID newMayorId, UUID newNationId) implements UltimatumDemand {
        @Override public String kind() { return "transfer_town"; }
        @Override public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind());
            t.putUUID("townId", townId);
            if (newMayorId != null) t.putUUID("newMayorId", newMayorId);
            if (newNationId != null) t.putUUID("newNationId", newNationId);
            return t;
        }
    }

    record KickPlayer(UUID playerId, WarSubject from) implements UltimatumDemand {
        @Override public String kind() { return "kick_player"; }
        @Override public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind());
            t.putUUID("playerId", playerId);
            t.put("from", from.toNbt());
            return t;
        }
    }

    record KickTownFromNation(UUID townId) implements UltimatumDemand {
        @Override public String kind() { return "kick_town_from_nation"; }
        @Override public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind());
            t.putUUID("townId", townId);
            return t;
        }
    }

    record UnclaimChunk(ResourceLocation dimensionId, long chunkKey) implements UltimatumDemand {
        @Override public String kind() { return "unclaim_chunk"; }
        @Override public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind());
            t.putString("dim", dimensionId.toString());
            t.putLong("chunkKey", chunkKey);
            return t;
        }
    }

    record DisbandTown(UUID townId) implements UltimatumDemand {
        @Override public String kind() { return "disband_town"; }
        @Override public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind());
            t.putUUID("townId", townId);
            return t;
        }
    }

    record DisbandNation(UUID nationId) implements UltimatumDemand {
        @Override public String kind() { return "disband_nation"; }
        @Override public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind());
            t.putUUID("nationId", nationId);
            return t;
        }
    }

    record RenameSubject(WarSubject subject, String newName) implements UltimatumDemand {
        @Override public String kind() { return "rename_subject"; }
        @Override public CompoundTag toNbt() {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind());
            t.put("subject", subject.toNbt());
            t.putString("newName", newName);
            return t;
        }
    }
}