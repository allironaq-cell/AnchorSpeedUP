package com.arlegendz.anchorcharge;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

/**
 * Key 3 (default, rebindable):
 *   tick 1: hotbar jumps to the ANCHOR slot + right click (place)
 *   tick 2: hotbar jumps to the GLOWSTONE slot + right click (charge x1)
 *   (1 tick = 0.05 s between the two, the smallest gap where both slots are still visible on screen)
 *
 * Key 1 (default, rebindable):
 *   from any hotbar slot: jumps to the TOTEM slot + right click, same tick.
 */
public class AnchorChargeClient implements ClientModInitializer {

    private KeyBinding runKey;
    private KeyBinding totemKey;

    private int step = 0; // 0 = idle, 1 = anchor slot + place, 2 = glowstone slot + charge
    private int anchorSlot = -1;
    private int glowSlot = -1;
    private BlockHitResult hit;
    private BlockPos anchorPos;
    private Direction side;

    @Override
    public void onInitializeClient() {
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("anchorcharge", "general"));

        runKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.anchorcharge.run", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_3, category));
        totemKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.anchorcharge.totem", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_1, category));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(MinecraftClient mc) {
        while (totemKey.wasPressed()) {
            if (step == 0) doTotem(mc);
        }
        while (runKey.wasPressed()) {
            if (step == 0) start(mc);
        }
        if (step == 0) return;

        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            step = 0;
            return;
        }

        if (step == 1) {
            // slot -> anchor, then right click to place it
            mc.player.getInventory().setSelectedSlot(anchorSlot);
            ActionResult r = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
            if (r.isAccepted()) mc.player.swingHand(Hand.MAIN_HAND);
            step = 2;
        } else if (step == 2) {
            // slot -> glowstone, then right click the anchor once to charge it
            step = 0;
            if (!mc.world.getBlockState(anchorPos).isOf(Blocks.RESPAWN_ANCHOR)) return;
            mc.player.getInventory().setSelectedSlot(glowSlot);
            Vec3d pos = Vec3d.ofCenter(anchorPos).add(
                    side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
            BlockHitResult chargeHit = new BlockHitResult(pos, side, anchorPos, false);
            ActionResult r = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, chargeHit);
            if (r.isAccepted()) mc.player.swingHand(Hand.MAIN_HAND);
        }
    }

    /** Key 1: from any slot -> totem slot + right click. */
    private void doTotem(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null) return;
        int totemSlot = find(mc, Items.TOTEM_OF_UNDYING);
        if (totemSlot < 0) return;

        mc.player.getInventory().setSelectedSlot(totemSlot);

        ActionResult r;
        if (mc.crosshairTarget instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            r = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, bhr);
        } else {
            r = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
        }
        if (r.isAccepted()) mc.player.swingHand(Hand.MAIN_HAND);
    }

    private void start(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || mc.currentScreen != null) return;
        if (!(mc.crosshairTarget instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) return;

        glowSlot = find(mc, Items.GLOWSTONE);
        anchorSlot = find(mc, Items.RESPAWN_ANCHOR);
        if (glowSlot < 0) return;

        BlockPos target = bhr.getBlockPos();
        boolean existing = mc.world.getBlockState(target).isOf(Blocks.RESPAWN_ANCHOR);
        if (!existing && anchorSlot < 0) return;

        hit = bhr;
        side = bhr.getSide();
        anchorPos = existing ? target : target.offset(side);
        step = existing ? 2 : 1; // already looking at an anchor? just charge it
    }

    private static int find(MinecraftClient mc, Item item) {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }
}
