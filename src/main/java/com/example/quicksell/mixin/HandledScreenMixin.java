package com.example.quicksell.mixin;

import com.example.quicksell.QuickSellManager;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {
    @Inject(
            method = "onMouseClick(Lnet/minecraft/screen/slot/Slot;IILnet/minecraft/screen/slot/SlotActionType;)V",
            at = @At("HEAD")
    )
    private void quickSell$onSlotClick(Slot slot, int slotId, int button, SlotActionType actionType, CallbackInfo ci) {
        // Plain left-click (pickup) on a real item.
        if (button != 0 || actionType != SlotActionType.PICKUP || slot == null || !slot.hasStack()) {
            return;
        }
        QuickSellManager.triggerSnakeClicks((HandledScreen<?>) (Object) this, slot);
    }
}
