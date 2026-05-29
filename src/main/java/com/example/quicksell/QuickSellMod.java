package com.example.quicksell;

import com.example.quicksell.mixin.HandledScreenAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public class QuickSellMod implements ClientModInitializer {
    private static final int BUTTON_WIDTH = 96;
    private static final int BUTTON_HEIGHT = 20;

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            // Only the player inventory and chest-style containers get the toggle.
            if (screen instanceof InventoryScreen || screen instanceof GenericContainerScreen) {
                addToggleButton((HandledScreen<?>) screen, scaledHeight);
            }
        });
    }

    private void addToggleButton(HandledScreen<?> screen, int scaledHeight) {
        int guiLeft = ((HandledScreenAccessor) screen).quickSell$getX();

        // Just to the left of the GUI panel, vertically centered on screen.
        int x = Math.max(2, guiLeft - BUTTON_WIDTH - 8);
        int y = (scaledHeight - BUTTON_HEIGHT) / 2;

        ButtonWidget button = ButtonWidget.builder(buttonLabel(), b -> {
            QuickSellManager.enabled = !QuickSellManager.enabled;
            b.setMessage(buttonLabel());
        }).dimensions(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build();

        Screens.getButtons(screen).add(button);
    }

    private static Text buttonLabel() {
        return Text.literal("Quick Sell: " + (QuickSellManager.enabled ? "ON" : "OFF"));
    }
}
