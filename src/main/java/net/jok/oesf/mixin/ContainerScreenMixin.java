package net.jok.oesf.mixin;

import meteordevelopment.meteorclient.systems.modules.Modules;
import net.jok.oesf.UiExport;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin extends Screen {
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Shadow public abstract AbstractContainerMenu getMenu();

    private ContainerScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void oesf$addExportButton(CallbackInfo ci) {
        UiExport module = Modules.get().get(UiExport.class);
        if (module == null || !module.isActive() || getMenu() instanceof InventoryMenu) return;

        // Offset to the right of Meteor's Steal/Dump buttons
        addRenderableWidget(new Button.Builder(Component.literal("Export JSON"), b -> module.export(getMenu(), getTitle()))
            .pos(leftPos + 86, Math.max(0, topPos - 22))
            .size(70, 20)
            .build());
    }
}
