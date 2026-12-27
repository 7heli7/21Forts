package com.gurennya.twentyoneforts.server.command;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.chunk.ChunkType;
import com.gurennya.twentyoneforts.core.chunk.ChunkTypeRegistry;
import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import com.gurennya.twentyoneforts.core.chunk.Relation;
import com.gurennya.twentyoneforts.server.protection.RelationResolver;
import com.gurennya.twentyoneforts.server.storage.ChunkClaimStorage;
import com.mojang.brigadier.arguments.BoolArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = TwentyOneForts.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class ChunkDebugCommands {

    private ChunkDebugCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("chunkinfo")
                        .executes(ctx -> info(ctx.getSource()))
        );

        event.getDispatcher().register(
                Commands.literal("chunkclaim")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("type", ResourceLocationArgument.id())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                                        ChunkTypeRegistry.all().stream().map(ChunkType::id)::iterator,
                                        builder
                                ))
                                .executes(ctx -> claim(
                                        ctx.getSource(),
                                        ResourceLocationArgument.getId(ctx, "type")
                                )))
        );

        event.getDispatcher().register(
                Commands.literal("chunkunclaim")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> unclaim(ctx.getSource()))
        );

        event.getDispatcher().register(
                Commands.literal("chunkcontest")
                        .executes(ctx -> setContested(ctx.getSource(), true))
                        .then(Commands.argument("value", BoolArgumentType.bool())
                                .executes(ctx -> setContested(
                                        ctx.getSource(),
                                        BoolArgumentType.getBool(ctx, "value")
                                )))
        );
    }

    private static int info(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return 0;

        ServerLevel level = player.serverLevel();
        long key = ChunkPos.asLong(player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
        ClaimedChunk claim = ChunkClaimStorage.get(level).getClaim(key);

        if (claim == null) {
            source.sendSuccess(() -> Component.literal("Чанк: wilderness"), false);
            return 1;
        }

        Relation rel = RelationResolver.resolve(level, player, claim);
        var perms = claim.effectivePermissions(rel);
        var flags = claim.type().flags();

        source.sendSuccess(() -> Component.literal(String.format(
                "Тип: %s | contested=%s | owner=%s | relation=%s | perms[B=%s D=%s S=%s I=%s] | pvp=%s fire=%s exp=%s",
                claim.typeId(),
                claim.isContested(),
                claim.ownerTownId().toString().substring(0, 8),
                rel,
                perms.build(), perms.destroy(), perms.switchUse(), perms.itemUse(),
                flags.pvp(), flags.fire(), flags.explosions()
        )), false);
        return 1;
    }

    private static int claim(CommandSourceStack source, ResourceLocation typeId) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return 0;

        if (typeId.equals(ChunkTypeRegistry.WILDERNESS_ID) || ChunkTypeRegistry.get(typeId) == null) {
            source.sendFailure(Component.literal("Неизвестный или недопустимый тип чанка: " + typeId));
            return 0;
        }

        ServerLevel level = player.serverLevel();
        long key = ChunkPos.asLong(player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
        ClaimedChunk claim = new ClaimedChunk(key, player.getUUID(), typeId, System.currentTimeMillis());
        ChunkClaimStorage.get(level).putClaim(claim);

        source.sendSuccess(() -> Component.literal("Чанк заклеймлен как " + typeId), false);
        return 1;
    }

    private static int unclaim(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return 0;

        ServerLevel level = player.serverLevel();
        long key = ChunkPos.asLong(player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
        ClaimedChunk removed = ChunkClaimStorage.get(level).removeClaim(key);

        if (removed == null) {
            source.sendFailure(Component.literal("Этот чанк и так wilderness"));
            return 0;
        }

        source.sendSuccess(() -> Component.literal("Чанк освобождён (был " + removed.typeId() + ")"), false);
        return 1;
    }

    private static int setContested(CommandSourceStack source, boolean contested) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return 0;

        ServerLevel level = player.serverLevel();
        long key = ChunkPos.asLong(player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
        ChunkClaimStorage storage = ChunkClaimStorage.get(level);
        ClaimedChunk claim = storage.getClaim(key);

        if (claim == null || !claim.type().flags().allowContested()) {
            source.sendFailure(Component.literal("Флаг contested доступен только для territorial_claim"));
            return 0;
        }

        claim.setContested(contested);
        storage.setDirty();
        source.sendSuccess(() -> Component.literal("contested = " + claim.isContested()), false);
        return 1;
    }
}