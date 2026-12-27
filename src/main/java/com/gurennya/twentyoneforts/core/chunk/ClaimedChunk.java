package com.gurennya.twentyoneforts.core.chunk;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

public final class ClaimedChunk {

    private final long chunkKey;
    private UUID ownerTownId;
    private ResourceLocation typeId;
    private boolean contested;
    private final long claimedAtMillis;
    private final EnumMap<Relation, PermissionSet> permissionOverrides = new EnumMap<>(Relation.class);

    public ClaimedChunk(long chunkKey, UUID ownerTownId, ResourceLocation typeId, long claimedAtMillis) {
        this.chunkKey = chunkKey;
        this.ownerTownId = ownerTownId;
        this.typeId = typeId;
        this.claimedAtMillis = claimedAtMillis;
    }

    public long chunkKey() {
        return chunkKey;
    }

    public UUID ownerTownId() {
        return ownerTownId;
    }

    public void setOwnerTownId(UUID ownerTownId) {
        this.ownerTownId = ownerTownId;
    }

    public ResourceLocation typeId() {
        return typeId;
    }

    public ChunkType type() {
        return ChunkTypeRegistry.getOrWilderness(typeId);
    }

    public void setTypeId(ResourceLocation typeId) {
        this.typeId = typeId;
        ChunkType newType = ChunkTypeRegistry.getOrWilderness(typeId);
        // Сбрасываем оверрайды, которые не разрешены новым типом чанка
        permissionOverrides.keySet().removeIf(rel -> !newType.isRelationEditable(rel));
        if (!newType.flags().allowContested()) {
            this.contested = false;
        }
    }

    public boolean isContested() {
        return contested;
    }

    public void setContested(boolean contested) {
        this.contested = contested && type().flags().allowContested();
    }

    public long claimedAtMillis() {
        return claimedAtMillis;
    }

    public PermissionSet effectivePermissions(Relation relation) {
        ChunkType type = type();
        if (type.isRelationEditable(relation) && permissionOverrides.containsKey(relation)) {
            return permissionOverrides.get(relation);
        }
        return type.defaultPerms(relation);
    }

    public boolean setPermissionOverride(Relation relation, PermissionSet perms) {
        if (!type().isRelationEditable(relation)) {
            return false;
        }
        permissionOverrides.put(relation, perms);
        return true;
    }

    public void clearPermissionOverrides() {
        permissionOverrides.clear();
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("pos", chunkKey);
        tag.putUUID("owner", ownerTownId);
        tag.putString("type", typeId.toString());
        tag.putBoolean("contested", contested);
        tag.putLong("claimedAt", claimedAtMillis);

        if (!permissionOverrides.isEmpty()) {
            CompoundTag overrides = new CompoundTag();
            for (Map.Entry<Relation, PermissionSet> entry : permissionOverrides.entrySet()) {
                overrides.putByte(entry.getKey().name(), entry.getValue().toMask());
            }
            tag.put("overrides", overrides);
        }
        return tag;
    }

    public static ClaimedChunk fromNbt(CompoundTag tag) {
        long pos = tag.getLong("pos");
        UUID owner = tag.getUUID("owner");
        ResourceLocation typeId = ResourceLocation.tryParse(tag.getString("type"));
        if (typeId == null) {
            typeId = ChunkTypeRegistry.TERRITORIAL_ID;
        }
        long claimedAt = tag.getLong("claimedAt");

        ClaimedChunk claim = new ClaimedChunk(pos, owner, typeId, claimedAt);
        claim.setContested(tag.getBoolean("contested"));

        if (tag.contains("overrides")) {
            CompoundTag overrides = tag.getCompound("overrides");
            for (String key : overrides.getAllKeys()) {
                try {
                    Relation rel = Relation.valueOf(key);
                    claim.setPermissionOverride(rel, PermissionSet.fromMask(overrides.getByte(key)));
                } catch (IllegalArgumentException ignored) {
                    // Защита от переименования enum в будущих версиях
                }
            }
        }
        return claim;
    }
}