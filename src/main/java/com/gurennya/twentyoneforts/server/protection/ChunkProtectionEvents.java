package com.gurennya.twentyoneforts.server.protection;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import com.gurennya.twentyoneforts.core.chunk.PermissionSet;
import com.gurennya.twentyoneforts.core.chunk.Relation;
import com.gurennya.twentyoneforts.server.storage.ChunkClaimStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

@EventBusSubscriber(modid = TwentyOneForts.MODID)
public final class ChunkProtectionEvents {

    private ChunkProtectionEvents() {}

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Player player = event.getPlayer();
        BlockPos pos = event.getPos();

        ClaimedChunk claim = getClaim(level, pos);
        if (claim == null) return;

        Relation rel = RelationResolver.resolve(level, player, claim);
        PermissionSet perms = claim.effectivePermissions(rel);
        if (!perms.destroy()) {
            event.setCanceled(true);
            deny(player, "Нельзя ломать блоки в этом чанке (" + claim.typeId().getPath() + ")");
            return;
        }

        if (rel == Relation.OUTSIDER) {
            CasusBelliRecorder.record(level, player, claim, pos, CasusBelliRecorder.Action.BLOCK_BREAK);
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();

        ClaimedChunk claim = getClaim(level, pos);
        if (claim == null) return;

        // Запрещаем огонь в чанках с fire = false (даже если ставит не игрок)
        if (!claim.type().flags().fire() && event.getPlacedBlock().getBlock() instanceof BaseFireBlock) {
            event.setCanceled(true);
            return;
        }

        Entity entity = event.getEntity();
        if (!(entity instanceof Player player)) return;

        Relation rel = RelationResolver.resolve(level, player, claim);
        PermissionSet perms = claim.effectivePermissions(rel);
        if (!perms.build()) {
            event.setCanceled(true);
            deny(player, "Нельзя ставить блоки в этом чанке (" + claim.typeId().getPath() + ")");
            return;
        }

        if (rel == Relation.OUTSIDER) {
            CasusBelliRecorder.record(level, player, claim, pos, CasusBelliRecorder.Action.BLOCK_PLACE);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Player player = event.getEntity();
        BlockPos pos = event.getPos();

        ClaimedChunk claim = getClaim(level, pos);
        if (claim == null) return;

        Relation rel = RelationResolver.resolve(level, player, claim);
        PermissionSet perms = claim.effectivePermissions(rel);

        BlockState state = level.getBlockState(pos);
        if (isSwitchBlock(state, level, pos) && !perms.switchUse()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            deny(player, "Нельзя взаимодействовать с блоками в этом чанке");
            return;
        }

        ItemStack stack = event.getItemStack();
        if (!stack.isEmpty()) {
            if (stack.getItem() instanceof BlockItem) {
                if (!perms.build()) {
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.FAIL);
                    deny(player, "Нельзя ставить блоки в этом чанке");
                }
            } else if (!isEdible(stack) && !perms.itemUse()) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
                deny(player, "Нельзя использовать предметы в этом чанке");
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || isEdible(stack)) return;

        ClaimedChunk claim = getClaim(level, player.blockPosition());
        if (claim == null) return;

        Relation rel = RelationResolver.resolve(level, player, claim);
        if (!claim.effectivePermissions(rel).itemUse()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            deny(player, "Нельзя использовать предметы в этом чанке");
        }
    }

    @SubscribeEvent
    public static void onPvpDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        if (!(victim.level() instanceof ServerLevel level)) return;
        if (!(event.getSource().getEntity() instanceof Player attacker)) return;
        if (com.gurennya.twentyoneforts.server.war.WarEvents.shouldBypassSafePvp(level, attacker, victim)) return;

        ClaimedChunk victimClaim = getClaim(level, victim.blockPosition());
        if (victimClaim != null && !victimClaim.type().flags().pvp()) {
            event.setCanceled(true);
            deny(attacker, "PvP отключено в этом чанке");
            return;
        }

        ClaimedChunk attackerClaim = getClaim(level, attacker.blockPosition());
        if (attackerClaim != null && !attackerClaim.type().flags().pvp()) {
            event.setCanceled(true);
            deny(attacker, "Нельзя атаковать из безопасного чанка");
        }
    }

    @SubscribeEvent
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ChunkClaimStorage storage = ChunkClaimStorage.get(level);

        event.getAffectedBlocks().removeIf(pos -> {
            ClaimedChunk claim = storage.getClaim(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
            return claim != null && !claim.type().flags().explosions();
        });
    }

    private static ClaimedChunk getClaim(ServerLevel level, BlockPos pos) {
        return ChunkClaimStorage.get(level).getClaim(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
    }

    private static boolean isSwitchBlock(BlockState state, ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) != null) return true;
        var block = state.getBlock();
        return block instanceof DoorBlock
                || block instanceof TrapDoorBlock
                || block instanceof FenceGateBlock
                || block instanceof ButtonBlock
                || block instanceof LeverBlock
                || block instanceof BedBlock;
    }

    private static boolean isEdible(ItemStack stack) {
        return stack.has(DataComponents.FOOD);
    }

    private static void deny(Player player, String message) {
        player.displayClientMessage(Component.literal(message), true);
    }
}