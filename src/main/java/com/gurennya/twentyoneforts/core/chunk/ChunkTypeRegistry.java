package com.gurennya.twentyoneforts.core.chunk;

import com.gurennya.twentyoneforts.TwentyOneForts;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ChunkTypeRegistry {

    private static final Map<ResourceLocation, ChunkType> TYPES = new LinkedHashMap<>();

    public static final ResourceLocation WILDERNESS_ID = id("wilderness");
    public static final ResourceLocation TERRITORIAL_ID = id("territorial_claim");
    public static final ResourceLocation RESIDENTIAL_ID = id("residential");
    public static final ResourceLocation TREASURY_ID = id("treasury");
    public static final ResourceLocation OUTPOST_ID = id("outpost");

    private static boolean initialized = false;

    private ChunkTypeRegistry() {}

    public static void initDefaults() {
        if (initialized) return;
        initialized = true;

        register(ChunkType.builder(WILDERNESS_ID)
                .mapColor(0x00000000)
                .allRelations(PermissionSet.ALL)
                .flags(ChunkTypeFlags.WILDERNESS)
                .build());

        // territorial claims: outsider имеет все права; pvp, fire, explosions = on; даёт повод для ультиматума
        register(ChunkType.builder(TERRITORIAL_ID)
                .mapColor(0x664CAF50)
                .allRelations(PermissionSet.ALL)
                .flags(new ChunkTypeFlags(
                        true, true, true,
                        true,   // triggersCasusBelliOnModify
                        false, false, false,
                        true    // allowContested
                ))
                .upkeep(1.0, 0.25)
                .limitFraction(size -> 1.0)
                .build());

        // residential: outsider = switch/itemuse, nation = настраиваемо; fire/explosions = off, pvp = on
        // 10-20 чанков -> ~40%, 100-200 чанков -> ~25%
        register(ChunkType.builder(RESIDENTIAL_ID)
                .mapColor(0x882196F3)
                .perm(Relation.STAFF, PermissionSet.ALL)
                .perm(Relation.RESIDENT, PermissionSet.ALL)
                .perm(Relation.NATION, PermissionSet.INTERACT_ONLY)
                .perm(Relation.ALLY, PermissionSet.INTERACT_ONLY)
                .perm(Relation.OUTSIDER, PermissionSet.INTERACT_ONLY)
                .editable(Relation.NATION)
                .flags(new ChunkTypeFlags(
                        true, false, false,
                        false, false, false, false, false
                ))
                .upkeep(4.0, 1.0)
                .limitFraction(ChunkType.linearFraction(20, 0.40, 100, 0.25))
                .build());

        // treasury: outsider/nation/ally без прав; pvp, fire, explosions = off
        // 10-20 чанков -> ~10%, 100-200 чанков -> ~5%
        register(ChunkType.builder(TREASURY_ID)
                .mapColor(0x99FFC107)
                .perm(Relation.STAFF, PermissionSet.ALL)
                .perm(Relation.RESIDENT, PermissionSet.NONE)
                .perm(Relation.NATION, PermissionSet.NONE)
                .perm(Relation.ALLY, PermissionSet.NONE)
                .perm(Relation.OUTSIDER, PermissionSet.NONE)
                .flags(new ChunkTypeFlags(
                        false, false, false,
                        false, false, false,
                        true,   // countsAsSafeShelter
                        false
                ))
                .upkeep(10.0, 2.5)
                .limitFraction(ChunkType.linearFraction(20, 0.10, 100, 0.05))
                .build());

        // outpost: аналог treasury, настраиваемые права nation/ally, ставится только в 24ч до войны
        register(ChunkType.builder(OUTPOST_ID)
                .mapColor(0x99E91E63)
                .perm(Relation.STAFF, PermissionSet.ALL)
                .perm(Relation.RESIDENT, PermissionSet.ALL)
                .perm(Relation.NATION, PermissionSet.NONE)
                .perm(Relation.ALLY, PermissionSet.NONE)
                .perm(Relation.OUTSIDER, PermissionSet.NONE)
                .editable(Relation.NATION, Relation.ALLY)
                .flags(new ChunkTypeFlags(
                        false, false, false,
                        false,
                        true,   // warPrepOnly
                        true,   // autoUnclaimAfterWar
                        true,   // countsAsSafeShelter
                        false
                ))
                .upkeep(0.0, 0.0)
                .limitFraction(size -> 1.0)
                .build());
    }

    public static void register(ChunkType type) {
        ResourceLocation key = type.id();
        if (TYPES.containsKey(key)) {
            throw new IllegalArgumentException("ChunkType already registered: " + key);
        }
        TYPES.put(key, type);
    }

    public static ChunkType get(ResourceLocation id) {
        return TYPES.get(id);
    }

    public static ChunkType getOrWilderness(ResourceLocation id) {
        ChunkType type = TYPES.get(id);
        return type != null ? type : getWilderness();
    }

    public static ChunkType getWilderness() {
        return TYPES.get(WILDERNESS_ID);
    }

    public static Collection<ChunkType> all() {
        return Collections.unmodifiableCollection(TYPES.values());
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TwentyOneForts.MODID, path);
    }
}