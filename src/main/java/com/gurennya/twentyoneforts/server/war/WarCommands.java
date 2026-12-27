package com.gurennya.twentyoneforts.server.war;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.town.Town;
import com.gurennya.twentyoneforts.core.town.WarSubject;
import com.gurennya.twentyoneforts.core.war.UltimatumDemand;
import com.gurennya.twentyoneforts.core.war.WarDeathRecord;
import com.gurennya.twentyoneforts.core.war.WarPhase;
import com.gurennya.twentyoneforts.core.war.WarRecord;
import com.gurennya.twentyoneforts.server.storage.TownStorage;
import com.gurennya.twentyoneforts.server.storage.WarStorage;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = TwentyOneForts.MODID)
public final class WarCommands {

    private WarCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("war")
                        .then(Commands.literal("list")
                                .executes(ctx -> listWars(ctx.getSource())))
                        .then(Commands.literal("declare")
                                .then(Commands.literal("player")
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
                                                        .executes(ctx -> declarePlayer(
                                                                ctx.getSource(),
                                                                EntityArgument.getPlayer(ctx, "target"),
                                                                DoubleArgumentType.getDouble(ctx, "amount")
                                                        )))))
                                .then(Commands.literal("town")
                                        .then(Commands.argument("targetTown", StringArgumentType.word())
                                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
                                                        .executes(ctx -> declareTown(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(ctx, "targetTown"),
                                                                DoubleArgumentType.getDouble(ctx, "amount")
                                                        ))))))
                        .then(Commands.literal("accept")
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .executes(ctx -> accept(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                        .then(Commands.literal("reject")
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .executes(ctx -> reject(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                        .then(Commands.literal("withdraw")
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .executes(ctx -> withdraw(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                        .then(Commands.literal("startnow")
                                .requires(s -> s.hasPermission(2))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .executes(ctx -> startNow(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                        .then(Commands.literal("pause")
                                .requires(s -> s.hasPermission(2))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .executes(ctx -> pause(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                        .then(Commands.literal("resume")
                                .requires(s -> s.hasPermission(2))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .executes(ctx -> resume(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                        .then(Commands.literal("setlives")
                                .requires(s -> s.hasPermission(2))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .then(Commands.argument("side", StringArgumentType.word())
                                                .then(Commands.argument("lives", IntegerArgumentType.integer(0))
                                                        .executes(ctx -> setLives(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(ctx, "id"),
                                                                StringArgumentType.getString(ctx, "side"),
                                                                IntegerArgumentType.getInteger(ctx, "lives")
                                                        ))))))
                        .then(Commands.literal("deaths")
                                .requires(s -> s.hasPermission(2))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .executes(ctx -> deaths(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
        );
    }

    private static int listWars(CommandSourceStack src) {
        var ongoing = WarStorage.get(src.getServer()).getOngoingWars();
        if (ongoing.isEmpty()) {
            src.sendSuccess(() -> Component.literal("Активных ультиматумов/войн нет."), false);
            return 1;
        }
        long now = System.currentTimeMillis();
        for (WarRecord w : ongoing) {
            long secLeft = Math.max(0, (w.phaseDeadlineMillis() - now) / 1000);
            src.sendSuccess(() -> Component.literal(String.format(
                    "[%s] %s | %s vs %s | lives=%d:%d | left=%ds",
                    WarService.shortId(w.id()), w.phase(),
                    WarService.describeSubject(src.getServer(), w.attacker()),
                    WarService.describeSubject(src.getServer(), w.defender()),
                    w.attackerLives(), w.defenderLives(), secLeft
            )), false);
        }
        return ongoing.size();
    }

    private static int declarePlayer(CommandSourceStack src, ServerPlayer target, double amount) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        WarRecord war = WarService.declareUltimatum(
                src.getServer(),
                new WarSubject.PlayerSubject(player.getUUID()),
                new WarSubject.PlayerSubject(target.getUUID()),
                new UltimatumDemand.PayAmount(amount)
        );
        if (war == null) {
            src.sendFailure(Component.literal("Не удалось объявить ультиматум."));
            return 0;
        }
        return 1;
    }

    private static int declareTown(CommandSourceStack src, String targetTownName, double amount) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        TownStorage towns = TownStorage.get(src.getServer());
        Town myTown = towns.getTownOfPlayer(player.getUUID());
        Town targetTown = towns.getTownByName(targetTownName);
        if (myTown == null || !myTown.isStaff(player.getUUID()) || targetTown == null) {
            src.sendFailure(Component.literal("Нужны права мэра/комэра и существующий город-цель."));
            return 0;
        }

        WarRecord war = WarService.declareUltimatum(
                src.getServer(),
                new WarSubject.TownSubject(myTown.id()),
                new WarSubject.TownSubject(targetTown.id()),
                new UltimatumDemand.PayAmount(amount)
        );
        if (war == null) {
            src.sendFailure(Component.literal("Не удалось объявить ультиматум (возможно, цель уже в войне)."));
            return 0;
        }
        return 1;
    }

    private static int accept(CommandSourceStack src, String id) {
        WarRecord war = WarService.findWarByPrefix(src.getServer(), id);
        if (war == null || !WarService.acceptUltimatum(src.getServer(), war)) {
            src.sendFailure(Component.literal("Ультиматум не найден или не в фазе PENDING."));
            return 0;
        }
        return 1;
    }

    private static int reject(CommandSourceStack src, String id) {
        WarRecord war = WarService.findWarByPrefix(src.getServer(), id);
        if (war == null || !WarService.rejectUltimatum(src.getServer(), war)) {
            src.sendFailure(Component.literal("Ультиматум не найден или не в фазе PENDING."));
            return 0;
        }
        return 1;
    }

    private static int withdraw(CommandSourceStack src, String id) {
        WarRecord war = WarService.findWarByPrefix(src.getServer(), id);
        if (war == null || !WarService.withdrawUltimatum(src.getServer(), war)) {
            src.sendFailure(Component.literal("Ультиматум не найден или не в фазе PENDING."));
            return 0;
        }
        return 1;
    }

    private static int startNow(CommandSourceStack src, String id) {
        WarRecord war = WarService.findWarByPrefix(src.getServer(), id);
        if (war == null || (war.phase() != WarPhase.PENDING && war.phase() != WarPhase.PREPARATION)) {
            src.sendFailure(Component.literal("Война не найдена или уже идёт/завершена."));
            return 0;
        }
        WarService.startActiveBattle(src.getServer(), war, System.currentTimeMillis());
        return 1;
    }

    private static int pause(CommandSourceStack src, String id) {
        WarRecord war = WarService.findWarByPrefix(src.getServer(), id);
        if (war == null) return 0;
        war.pauseForReview(System.currentTimeMillis());
        WarStorage.get(src.getServer()).markChanged();
        WarService.broadcast(src.getServer(), "Война [" + WarService.shortId(war.id()) + "] поставлена на паузу администратором.");
        return 1;
    }

    private static int resume(CommandSourceStack src, String id) {
        WarRecord war = WarService.findWarByPrefix(src.getServer(), id);
        if (war == null) return 0;
        war.resumeFromReview(System.currentTimeMillis());
        WarStorage.get(src.getServer()).markChanged();
        WarService.broadcast(src.getServer(), "Война [" + WarService.shortId(war.id()) + "] снята с паузы.");
        return 1;
    }

    private static int setLives(CommandSourceStack src, String id, String sideStr, int lives) {
        WarRecord war = WarService.findWarByPrefix(src.getServer(), id);
        if (war == null) return 0;
        WarRecord.Side side = sideStr.equalsIgnoreCase("attacker") ? WarRecord.Side.ATTACKER
                : sideStr.equalsIgnoreCase("defender") ? WarRecord.Side.DEFENDER : WarRecord.Side.NONE;
        if (side == WarRecord.Side.NONE) {
            src.sendFailure(Component.literal("Сторона: attacker или defender."));
            return 0;
        }
        war.setLives(side, lives);
        WarStorage.get(src.getServer()).markChanged();
        src.sendSuccess(() -> Component.literal("Установлены жизни: " + side + "=" + lives), false);
        return 1;
    }

    private static int deaths(CommandSourceStack src, String id) {
        WarRecord war = WarService.findWarByPrefix(src.getServer(), id);
        if (war == null) return 0;
        if (war.deathLog().isEmpty()) {
            src.sendSuccess(() -> Component.literal("Лог смертей пуст."), false);
            return 1;
        }
        for (WarDeathRecord rec : war.deathLog()) {
            src.sendSuccess(() -> Component.literal(String.format(
                    "victim=%s killer=%s side=%s cause=%s",
                    WarService.shortId(rec.victimId()),
                    rec.killerId() != null ? WarService.shortId(rec.killerId()) : "environment",
                    rec.victimSide(),
                    rec.cause()
            )), false);
        }
        return war.deathLog().size();
    }
}