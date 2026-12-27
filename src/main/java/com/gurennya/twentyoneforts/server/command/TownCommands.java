package com.gurennya.twentyoneforts.server.command;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.chunk.ChunkType;
import com.gurennya.twentyoneforts.core.chunk.ChunkTypeRegistry;
import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import com.gurennya.twentyoneforts.core.town.Town;
import com.gurennya.twentyoneforts.server.storage.ChunkClaimStorage;
import com.gurennya.twentyoneforts.server.storage.TownStorage;
import com.gurennya.twentyoneforts.server.storage.WarStorage;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = TwentyOneForts.MODID)
public final class TownCommands {

    private TownCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("town")
                        .then(Commands.literal("create")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(ctx -> create(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                        .then(Commands.literal("info")
                                .executes(ctx -> info(ctx.getSource())))
                        .then(Commands.literal("claim")
                                .then(Commands.argument("type", ResourceLocationArgument.id())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                                                ChunkTypeRegistry.all().stream().map(ChunkType::id)::iterator,
                                                builder
                                        ))
                                        .executes(ctx -> claim(ctx.getSource(), ResourceLocationArgument.getId(ctx, "type")))))
                        .then(Commands.literal("add")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> add(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                        .then(Commands.literal("transfer")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.argument("newMayor", EntityArgument.player())
                                        .executes(ctx -> transfer(ctx.getSource(), EntityArgument.getPlayer(ctx, "newMayor"), true))
                                        .then(Commands.argument("kickOld", BoolArgumentType.bool())
                                                .executes(ctx -> transfer(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "newMayor"),
                                                        BoolArgumentType.getBool(ctx, "kickOld")
                                                )))))
                        .then(Commands.literal("disband")
                                .executes(ctx -> disband(ctx.getSource())))
                        .then(Commands.literal("unclaim")
                                .executes(ctx -> unclaim(ctx.getSource())))
        );
    }

    private static int create(CommandSourceStack src, String name) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        Town town = TownStorage.get(src.getServer()).createTown(name, player.getUUID());
        if (town == null) {
            src.sendFailure(Component.literal("Не удалось создать город (вы уже в городе или имя занято)"));
            return 0;
        }
        src.sendSuccess(() -> Component.literal("Город создан: " + town.name()), false);
        return 1;
    }

    private static int info(CommandSourceStack src) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        Town town = TownStorage.get(src.getServer()).getTownOfPlayer(player.getUUID());
        if (town == null) {
            src.sendFailure(Component.literal("Вы не состоите в городе"));
            return 0;
        }
        int chunkCount = ChunkClaimStorage.get(player.serverLevel()).getClaimsByTown(town.id()).size();
        src.sendSuccess(() -> Component.literal(String.format(
                "Город: %s | жителей: %d | чанков: %d | казна: %.2f | warLock=%s",
                town.name(), town.residents().size(), chunkCount, town.balance(), town.isLockedForWar()
        )), false);
        return 1;
    }

    private static int claim(CommandSourceStack src, ResourceLocation typeId) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        Town town = TownStorage.get(src.getServer()).getTownOfPlayer(player.getUUID());
        if (town == null || !town.isStaff(player.getUUID())) {
            src.sendFailure(Component.literal("Клеймить может только мэр/комэр города"));
            return 0;
        }
        if (typeId.equals(ChunkTypeRegistry.WILDERNESS_ID) || ChunkTypeRegistry.get(typeId) == null) {
            src.sendFailure(Component.literal("Неизвестный тип чанка: " + typeId));
            return 0;
        }

        ChunkClaimStorage claims = ChunkClaimStorage.get(player.serverLevel());
        long key = ChunkPos.asLong(player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
        ClaimedChunk existing = claims.getClaim(key);
        if (existing != null && !existing.ownerTownId().equals(town.id())) {
            src.sendFailure(Component.literal("Этот чанк уже принадлежит другому городу"));
            return 0;
        }

        claims.putClaim(new ClaimedChunk(key, town.id(), typeId, System.currentTimeMillis()));
        src.sendSuccess(() -> Component.literal("Чанк заклеймлен для " + town.name() + " как " + typeId), false);
        return 1;
    }

    private static int add(CommandSourceStack src, ServerPlayer target) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        TownStorage storage = TownStorage.get(src.getServer());
        Town town = storage.getTownOfPlayer(player.getUUID());
        if (town == null || !town.isStaff(player.getUUID())) {
            src.sendFailure(Component.literal("Приглашать может только мэр/комэр"));
            return 0;
        }
        if (WarStorage.get(src.getServer()).isTownJoinBlocked(target.getUUID(), System.currentTimeMillis())) {
            src.sendFailure(Component.literal("Игроку временно запрещено вступать в города (48ч после поражения)."));
            return 0;
        }
        if (!storage.addResident(town.id(), target.getUUID())) {
            src.sendFailure(Component.literal("Игрок уже состоит в городе"));
            return 0;
        }
        src.sendSuccess(() -> Component.literal(target.getName().getString() + " добавлен в " + town.name()), false);
        return 1;
    }

    private static int transfer(CommandSourceStack src, ServerPlayer newMayor, boolean kickOld) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        TownStorage storage = TownStorage.get(src.getServer());
        Town town = storage.getTownOfPlayer(player.getUUID());
        if (town == null) {
            src.sendFailure(Component.literal("Вы не состоите в городе"));
            return 0;
        }
        if (!storage.transferTown(town.id(), newMayor.getUUID(), null, kickOld)) {
            src.sendFailure(Component.literal("Передача невозможна (проверьте, не состоит ли новый мэр в другом городе)"));
            return 0;
        }
        src.sendSuccess(() -> Component.literal("Город " + town.name() + " передан игроку " + newMayor.getName().getString()), false);
        return 1;
    }

    private static int disband(CommandSourceStack src) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        TownStorage storage = TownStorage.get(src.getServer());
        Town town = storage.getTownOfPlayer(player.getUUID());
        if (town == null || !town.mayorId().equals(player.getUUID())) {
            src.sendFailure(Component.literal("Удалить город может только мэр"));
            return 0;
        }
        if (town.isLockedForWar()) {
            src.sendFailure(Component.literal("Нельзя удалить город во время ультиматума или войны"));
            return 0;
        }
        String name = town.name();
        storage.disbandTown(src.getServer(), town.id());
        src.sendSuccess(() -> Component.literal("Город " + name + " удалён"), false);
        return 1;
    }

    private static int unclaim(CommandSourceStack src) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        Town town = TownStorage.get(src.getServer()).getTownOfPlayer(player.getUUID());
        if (town == null || !town.isStaff(player.getUUID())) {
            src.sendFailure(Component.literal("Снимать клейм может только мэр/комэр города"));
            return 0;
        }

        ChunkClaimStorage claims = ChunkClaimStorage.get(player.serverLevel());
        long key = ChunkPos.asLong(player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
        ClaimedChunk existing = claims.getClaim(key);
        if (existing == null || !existing.ownerTownId().equals(town.id())) {
            src.sendFailure(Component.literal("Этот чанк не принадлежит вашему городу"));
            return 0;
        }

        claims.removeClaim(key);
        src.sendSuccess(() -> Component.literal("Чанк освобождён (город " + town.name() + ")"), false);
        return 1;
    }
}