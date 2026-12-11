package com.donutbot;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryEntry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Comparator;

public class BotLogic {
    private enum State { FARM, OPEN_ANVIL, WAIT_SCREEN, PUT_SWORD, PUT_BOOK, WAIT_OUTPUT, TAKE_OUTPUT, PLACE_BACK, ABORT_RETURN, CLOSE }

    private record Need(RegistryKey<Enchantment> key, int level) {}
    private static final Need[] ORDER = {
            new Need(Enchantments.SHARPNESS, 5),
            new Need(Enchantments.MENDING, 1),
            new Need(Enchantments.UNBREAKING, 3)
    };

    private static class Job {
        int swordSlot;      // hotbar index 1..8
        int bookSlot;       // main inventory index 9..35
        Need need;
    }

    private static State state = State.FARM;
    private static EndermanEntity target;
    private static Job job;
    private static BlockPos anvilPos;
    private static int wait = 0;
    private static int timeout = 0;
    private static int neededLevels = 0;   // after a failed attempt, wait until we have this many levels
    private static int farmPause = 0;

    public static void reset() {
        state = State.FARM; target = null; job = null; anvilPos = null; wait = 0; timeout = 0; farmPause = 0;
    }

    private static void msg(MinecraftClient mc, String s) {
        if (mc.player != null) mc.player.sendMessage(Text.literal("[DonutBot] " + s), true);
    }

    private static void stop(MinecraftClient mc, String why) {
        BotConfig.enabled = false;
        msg(mc, "Stopped: " + why);
        reset();
    }

    public static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;

        if (p.getHealth() < BotConfig.minHealth) { stop(mc, "low health"); return; }

        if (wait > 0) { wait--; return; }

        // The bot ALWAYS hits with hotbar slot 1 only, and it must be a sword
        if (!p.getInventory().getStack(0).isIn(ItemTags.SWORDS)) { stop(mc, "hotbar slot 1 is not a sword"); return; }

        switch (state) {
            case FARM -> farmTick(mc, p);
            case OPEN_ANVIL -> openAnvil(mc, p);
            case WAIT_SCREEN -> {
                if (p.currentScreenHandler instanceof AnvilScreenHandler) {
                    job = nextJob(mc);
                    if (job == null) { state = State.CLOSE; return; }
                    state = State.PUT_SWORD; wait = BotConfig.clickDelay;
                } else if (--timeout <= 0) { backToFarm(300); }
            }
            case PUT_SWORD -> { if (!inAnvil(p)) { backToFarm(100); return; } click(mc, 30 + job.swordSlot, SlotActionType.QUICK_MOVE); state = State.PUT_BOOK; }
            case PUT_BOOK -> { click(mc, job.bookSlot - 6, SlotActionType.QUICK_MOVE); state = State.WAIT_OUTPUT; timeout = 30; wait = BotConfig.clickDelay; }
            case WAIT_OUTPUT -> waitOutput(mc, p);
            case TAKE_OUTPUT -> { click(mc, 2, SlotActionType.PICKUP); state = State.PLACE_BACK; }
            case PLACE_BACK -> {
                click(mc, 30 + job.swordSlot, SlotActionType.PICKUP);
                job = nextJob(mc);
                if (job == null || p.experienceLevel < BotConfig.minLevel) { state = State.CLOSE; }
                else state = State.PUT_SWORD;
            }
            case ABORT_RETURN -> {
                // give the sword back to its original slot, then close
                click(mc, 0, SlotActionType.PICKUP);
                click(mc, 30 + job.swordSlot, SlotActionType.PICKUP);
                state = State.CLOSE;
            }
            case CLOSE -> { p.closeHandledScreen(); backToFarm(20); }
        }
        if (state != State.FARM && state != State.OPEN_ANVIL && state != State.WAIT_SCREEN && state != State.CLOSE) {
            if (wait == 0) wait = BotConfig.clickDelay;
        }
    }

    private static boolean inAnvil(ClientPlayerEntity p) { return p.currentScreenHandler instanceof AnvilScreenHandler; }

    private static void click(MinecraftClient mc, int slot, SlotActionType type) {
        mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, slot, 0, type, mc.player);
    }

    private static void backToFarm(int pause) { state = State.FARM; farmPause = pause; job = null; }

    // ---------------- FARM ----------------
    private static void farmTick(MinecraftClient mc, ClientPlayerEntity p) {
        if (mc.currentScreen != null) return;
        if (farmPause > 0) { farmPause--; }

        // smart switch: enough levels and work to do and an anvil nearby -> go upgrade
        if (BotConfig.enchant && farmPause == 0 && p.experienceLevel >= Math.max(BotConfig.minLevel, neededLevels)) {
            if (nextJob(mc) != null && findAnvil(mc) != null) { state = State.OPEN_ANVIL; return; }
        }
        if (!BotConfig.farm) return;

        p.getInventory().selectedSlot = 0;

        if (target == null || !target.isAlive() || target.isRemoved() || p.squaredDistanceTo(target) > 64) {
            target = nearestEnderman(mc);   // tracking is cancelled automatically when it dies
        }
        if (target == null) return;

        Vec3d aim = target.getPos().add(0, target.getHeight() * 0.4, 0);
        lookAt(p, aim);

        // attack only when the sword indicator is full and the Enderman is under the crosshair
        if (p.getAttackCooldownProgress(0f) >= 1f
                && p.distanceTo(target) <= BotConfig.reach
                && mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() == target) {
            mc.interactionManager.attackEntity(p, target);
            p.swingHand(Hand.MAIN_HAND);
        }
    }

    // only Endermen are ever targeted - never players
    private static EndermanEntity nearestEnderman(MinecraftClient mc) {
        return mc.world.getEntitiesByClass(EndermanEntity.class, mc.player.getBoundingBox().expand(6), e -> e.isAlive())
                .stream().min(Comparator.comparingDouble(mc.player::squaredDistanceTo)).orElse(null);
    }

    private static void lookAt(ClientPlayerEntity p, Vec3d pos) {
        Vec3d d = pos.subtract(p.getEyePos());
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, flat));
        p.setYaw(MathHelper.lerpAngleDegrees(BotConfig.lookSpeed, p.getYaw(), yaw));
        p.setPitch(MathHelper.clamp(MathHelper.lerp(BotConfig.lookSpeed, p.getPitch(), pitch), -90f, 90f));
    }

    // ---------------- ANVIL ----------------
    private static BlockPos findAnvil(MinecraftClient mc) {
        BlockPos base = mc.player.getBlockPos();
        BlockPos best = null; double bd = 1e9;
        for (BlockPos pos : BlockPos.iterate(base.add(-4, -3, -4), base.add(4, 3, 4))) {
            if (mc.world.getBlockState(pos).isIn(BlockTags.ANVIL)) {
                double d = mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos));
                if (d < bd && d <= 20) { bd = d; best = pos.toImmutable(); }
            }
        }
        return best;
    }

    private static void openAnvil(MinecraftClient mc, ClientPlayerEntity p) {
        if (mc.currentScreen != null) return;
        anvilPos = findAnvil(mc);
        if (anvilPos == null) { backToFarm(200); return; }
        Vec3d c = Vec3d.ofCenter(anvilPos);
        lookAt(p, c);
        mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, new BlockHitResult(c, Direction.UP, anvilPos, false));
        p.swingHand(Hand.MAIN_HAND);
        state = State.WAIT_SCREEN; timeout = 40;
    }

    private static void waitOutput(MinecraftClient mc, ClientPlayerEntity p) {
        if (!(p.currentScreenHandler instanceof AnvilScreenHandler h)) { backToFarm(100); return; }
        if (h.getSlot(2).getStack().isEmpty()) {
            if (--timeout <= 0) { state = State.ABORT_RETURN; }
            return;
        }
        int cost = h.getLevelCost();
        if (cost >= 40 || cost > p.experienceLevel) {
            neededLevels = Math.min(cost, 39);   // come back when we have enough levels
            state = State.ABORT_RETURN;
            msg(mc, "Need " + cost + " levels, going back to farm");
            return;
        }
        neededLevels = 0;
        state = State.TAKE_OUTPUT;
    }

    // find the first incomplete sword (hotbar 2..9) and a matching book anywhere in the main inventory
    private static Job nextJob(MinecraftClient mc) {
        var inv = mc.player.getInventory();
        for (int i = 1; i <= 8; i++) {
            ItemStack sword = inv.getStack(i);
            if (!sword.isIn(ItemTags.SWORDS)) continue;
            for (Need n : ORDER) {
                if (level(sword, n.key, false) >= n.level) continue;
                for (int m = 9; m <= 35; m++) {
                    ItemStack s = inv.getStack(m);
                    if (s.isOf(Items.ENCHANTED_BOOK) && level(s, n.key, true) >= n.level) {
                        Job j = new Job(); j.swordSlot = i; j.bookSlot = m; j.need = n; return j;
                    }
                }
                break; // missing book for this sword's next step: go to next sword
            }
        }
        return null;
    }

    private static int level(ItemStack s, RegistryKey<Enchantment> key, boolean book) {
        ItemEnchantmentsComponent comp = s.get(book ? DataComponentTypes.STORED_ENCHANTMENTS : DataComponentTypes.ENCHANTMENTS);
        if (comp == null) return 0;
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : comp.getEnchantmentEntries()) {
            if (e.getKey().matchesKey(key)) return e.getIntValue();
        }
        return 0;
    }
}
