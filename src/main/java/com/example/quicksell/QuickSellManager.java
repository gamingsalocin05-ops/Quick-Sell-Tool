package com.example.quicksell;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Drives the Quick Sell routine.
 *
 * <p>When the user left-clicks an item in their inventory, every other matching
 * item in the player inventory is clicked in a snake order using the game's own
 * slot-click path (not raw packets), with a randomized delay of 0.1-0.2s
 * between clicks.
 *
 * <p>Clicks fire on a background thread (for sub-tick timing) but the actual
 * {@code clickSlot} call is always dispatched back to the client thread. After a
 * pass completes, a <b>cleanup pass</b> lets the server settle, re-scans the
 * inventory for any matching items that didn't go through, and re-clicks them,
 * repeating up to {@link #MAX_PASSES} times.
 */
public final class QuickSellManager {
    /** Toggle state, flipped by the in-screen button. */
    public static volatile boolean enabled = false;

    private static final AtomicBoolean running = new AtomicBoolean(false);
    private static final Random RANDOM = new Random();

    /** Randomized delay between clicks: 0.1s - 0.2s. */
    private static final int MIN_DELAY_MS = 100;
    private static final int MAX_DELAY_MS = 200;
    /** Initial pass plus cleanup re-scans. */
    private static final int MAX_PASSES = 5;
    /** Let the server apply a pass before re-scanning for stragglers. */
    private static final long SETTLE_MS = 200;

    /**
     * Player-inventory indices in a VERTICAL snake. We walk one column at a time
     * moving right -> left across the 9 columns. Each column spans all four rows
     * (the 3 main-grid rows plus the hotbar slot directly below it). Columns
     * alternate direction: the first (rightmost) column goes top -> bottom
     * ("Down"), the next goes bottom -> top ("Up"), and so on. Hotbar slot 9
     * (index 8) is intentionally excluded.
     */
    private static final int[] SNAKE_ORDER = buildSnakeOrder();

    private QuickSellManager() {
    }

    /** Called from the slot-click mixin (client thread) to start a run. */
    public static void triggerSnakeClicks(HandledScreen<?> screen, Slot clickedSlot) {
        if (!enabled || running.get()) {
            return;
        }
        // Trigger only when the clicked slot is part of the player inventory.
        if (!(clickedSlot.inventory instanceof PlayerInventory)) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.interactionManager == null) {
            return;
        }

        Item target = clickedSlot.getStack().getItem();
        ScreenHandler handler = screen.getScreenHandler();
        int syncId = handler.syncId;

        // First pass: matching slots excluding the one the user clicked.
        List<Integer> firstTargets = collectMatchingSlots(handler, target, clickedSlot.id);
        if (firstTargets.isEmpty()) {
            return;
        }

        running.set(true);
        Thread worker = new Thread(() -> runClicks(client, syncId, target, firstTargets), "QuickSell");
        worker.setDaemon(true);
        worker.start();
    }

    private static void runClicks(MinecraftClient client, int syncId, Item target, List<Integer> firstTargets) {
        try {
            List<Integer> targets = firstTargets;
            for (int pass = 0; pass < MAX_PASSES; pass++) {
                if (pass > 0) {
                    // Let the previous pass apply server-side, then re-scan.
                    sleepQuietly(SETTLE_MS);
                    if (!stillValid(client, syncId)) {
                        return;
                    }
                    targets = scanMatching(client, syncId, target);
                    if (targets.isEmpty()) {
                        return; // everything went through
                    }
                }

                for (int slotId : targets) {
                    if (!stillValid(client, syncId)) {
                        return;
                    }
                    sleepQuietly(MIN_DELAY_MS + RANDOM.nextInt(MAX_DELAY_MS - MIN_DELAY_MS + 1));
                    if (!stillValid(client, syncId)) {
                        return;
                    }
                    client.execute(() -> {
                        if (stillValid(client, syncId) && client.interactionManager != null && client.player != null) {
                            client.interactionManager.clickSlot(syncId, slotId, 0, SlotActionType.PICKUP, client.player);
                        }
                    });
                }
            }
        } finally {
            running.set(false);
        }
    }

    /** Re-scans the inventory on the client thread for remaining matching items. */
    private static List<Integer> scanMatching(MinecraftClient client, int syncId, Item target) {
        CompletableFuture<List<Integer>> future = new CompletableFuture<>();
        client.execute(() -> {
            try {
                if (stillValid(client, syncId) && client.currentScreen instanceof HandledScreen<?> screen) {
                    future.complete(collectMatchingSlots(screen.getScreenHandler(), target, -1));
                } else {
                    future.complete(Collections.emptyList());
                }
            } catch (Throwable t) {
                future.complete(Collections.emptyList());
            }
        });
        try {
            return future.get(2, TimeUnit.SECONDS);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /** Player-inventory slot ids holding {@code target}, in snake order. */
    private static List<Integer> collectMatchingSlots(ScreenHandler handler, Item target, int excludeSlotId) {
        int[] indexToSlotId = new int[36];
        Arrays.fill(indexToSlotId, -1);
        for (Slot slot : handler.slots) {
            int index = slot.getIndex();
            if (slot.inventory instanceof PlayerInventory && index >= 0 && index < 36) {
                indexToSlotId[index] = slot.id;
            }
        }

        List<Integer> result = new ArrayList<>();
        for (int invIndex : SNAKE_ORDER) {
            int slotId = indexToSlotId[invIndex];
            if (slotId < 0 || slotId == excludeSlotId) {
                continue;
            }
            Slot slot = handler.slots.get(slotId);
            if (slot.hasStack() && slot.getStack().getItem() == target) {
                result.add(slotId);
            }
        }
        return result;
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean stillValid(MinecraftClient client, int syncId) {
        return enabled
                && client.player != null
                && client.currentScreen instanceof HandledScreen<?> screen
                && screen.getScreenHandler().syncId == syncId;
    }

    private static int[] buildSnakeOrder() {
        List<Integer> order = new ArrayList<>();
        // Columns right -> left. Index layout: main grid = 9 + row*9 + col
        // (row 0 = top .. 2 = bottom), hotbar = col. A column read top -> bottom
        // is therefore [9+col, 18+col, 27+col, col].
        int k = 0; // traversal position; even = Down (top->bottom), odd = Up
        for (int col = 8; col >= 0; col--, k++) {
            int[] column = {9 + col, 18 + col, 27 + col, col};
            if (k % 2 == 0) {
                for (int idx : column) {           // Down: top -> bottom
                    if (idx == 8) continue;        // skip hotbar slot 9
                    order.add(idx);
                }
            } else {
                for (int i = column.length - 1; i >= 0; i--) { // Up: bottom -> top
                    int idx = column[i];
                    if (idx == 8) continue;        // skip hotbar slot 9
                    order.add(idx);
                }
            }
        }

        int[] result = new int[order.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = order.get(i);
        }
        return result;
    }
}
