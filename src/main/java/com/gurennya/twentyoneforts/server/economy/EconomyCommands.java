package com.gurennya.twentyoneforts.server.economy;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.economy.EconomyAmounts;
import com.gurennya.twentyoneforts.core.economy.EconomyProvider;
import com.gurennya.twentyoneforts.core.town.Town;
import com.gurennya.twentyoneforts.server.storage.PlayerEconomyStorage;
import com.gurennya.twentyoneforts.server.storage.TownStorage;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = TwentyOneForts.MODID)
public final class EconomyCommands {

    private EconomyCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("balance")
                        .executes(ctx -> balance(ctx.getSource()))
        );

        event.getDispatcher().register(
                Commands.literal("pay")
                        .then(Commands.argument("target", EntityArgument.player())
                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.01))
                                        .executes(ctx -> pay(
                                                ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "target"),
                                                DoubleArgumentType.getDouble(ctx, "amount")
                                        ))))
        );

        event.getDispatcher().register(
                Commands.literal("eco")
                        .requires(s -> s.hasPermission(2))
                        .then(Commands.literal("give")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.01))
                                                .executes(ctx -> ecoGive(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "target"),
                                                        DoubleArgumentType.getDouble(ctx, "amount")
                                                )))))
                        .then(Commands.literal("take")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.01))
                                                .executes(ctx -> ecoTake(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "target"),
                                                        DoubleArgumentType.getDouble(ctx, "amount")
                                                )))))
                        .then(Commands.literal("set")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.0))
                                                .executes(ctx -> ecoSet(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "target"),
                                                        DoubleArgumentType.getDouble(ctx, "amount")
                                                )))))
        );

        event.getDispatcher().register(
                Commands.literal("townbank")
                        .then(Commands.literal("deposit")
                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.01))
                                        .executes(ctx -> townDeposit(
                                                ctx.getSource(),
                                                DoubleArgumentType.getDouble(ctx, "amount")
                                        ))))
                        .then(Commands.literal("withdraw")
                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.01))
                                        .executes(ctx -> townWithdraw(
                                                ctx.getSource(),
                                                DoubleArgumentType.getDouble(ctx, "amount")
                                        ))))
        );
    }

    private static int balance(CommandSourceStack src) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        long bal = EconomyService.get(src.getServer()).getBalance(player.getUUID());
        src.sendSuccess(() -> Component.literal("Ваш баланс: " + EconomyAmounts.format(bal)), false);
        return 1;
    }

    private static int pay(CommandSourceStack src, ServerPlayer target, double amount) {
        ServerPlayer sender = src.getPlayer();
        if (sender == null) return 0;

        long cents = EconomyAmounts.fromMajor(amount);
        EconomyProvider eco = EconomyService.get(src.getServer());
        if (!eco.transfer(sender.getUUID(), target.getUUID(), cents)) {
            src.sendFailure(Component.literal("Перевод невозможен (недостаточно средств или перевод самому себе)."));
            return 0;
        }
        String formatted = EconomyAmounts.format(cents);
        src.sendSuccess(() -> Component.literal("Вы перевели " + formatted + " игроку " + target.getName().getString()), false);
        target.sendSystemMessage(Component.literal("Вы получили " + formatted + " от " + sender.getName().getString()));
        return 1;
    }

    private static int ecoGive(CommandSourceStack src, ServerPlayer target, double amount) {
        long cents = EconomyAmounts.fromMajor(amount);
        EconomyService.get(src.getServer()).deposit(target.getUUID(), cents);
        src.sendSuccess(() -> Component.literal("Выдано " + EconomyAmounts.format(cents) + " игроку " + target.getName().getString()), false);
        return 1;
    }

    private static int ecoTake(CommandSourceStack src, ServerPlayer target, double amount) {
        long cents = EconomyAmounts.fromMajor(amount);
        if (!EconomyService.get(src.getServer()).withdraw(target.getUUID(), cents)) {
            src.sendFailure(Component.literal("У игрока недостаточно средств."));
            return 0;
        }
        src.sendSuccess(() -> Component.literal("Списано " + EconomyAmounts.format(cents) + " у игрока " + target.getName().getString()), false);
        return 1;
    }

    private static int ecoSet(CommandSourceStack src, ServerPlayer target, double amount) {
        long cents = EconomyAmounts.fromMajor(amount);
        PlayerEconomyStorage.get(src.getServer()).setBalance(target.getUUID(), cents);
        src.sendSuccess(() -> Component.literal("Баланс " + target.getName().getString() + " установлен: " + EconomyAmounts.format(cents)), false);
        return 1;
    }

    private static int townDeposit(CommandSourceStack src, double amount) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        TownStorage towns = TownStorage.get(src.getServer());
        Town town = towns.getTownOfPlayer(player.getUUID());
        if (town == null) {
            src.sendFailure(Component.literal("Вы не состоите в городе."));
            return 0;
        }

        long cents = EconomyAmounts.fromMajor(amount);
        if (!EconomyService.get(src.getServer()).withdraw(player.getUUID(), cents)) {
            src.sendFailure(Component.literal("Недостаточно средств."));
            return 0;
        }
        town.deposit(EconomyAmounts.toMajor(cents));
        towns.setDirty();
        src.sendSuccess(() -> Component.literal("Внесено " + EconomyAmounts.format(cents) + " в казну города " + town.name()), false);
        return 1;
    }

    private static int townWithdraw(CommandSourceStack src, double amount) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;

        TownStorage towns = TownStorage.get(src.getServer());
        Town town = towns.getTownOfPlayer(player.getUUID());
        if (town == null || !town.isStaff(player.getUUID())) {
            src.sendFailure(Component.literal("Снимать деньги из казны может только мэр/комэр."));
            return 0;
        }
        if (town.isLockedForWar()) {
            src.sendFailure(Component.literal("Вывод из казны заблокирован во время ультиматума или войны!"));
            return 0;
        }

        long cents = EconomyAmounts.fromMajor(amount);
        if (!town.withdraw(EconomyAmounts.toMajor(cents))) {
            src.sendFailure(Component.literal("В казне города недостаточно средств."));
            return 0;
        }
        towns.setDirty();
        EconomyService.get(src.getServer()).deposit(player.getUUID(), cents);
        src.sendSuccess(() -> Component.literal("Снято " + EconomyAmounts.format(cents) + " из казны города " + town.name()), false);
        return 1;
    }
}