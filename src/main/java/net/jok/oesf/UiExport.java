package net.jok.oesf;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.Utils;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class UiExport extends Module {
    private final SettingGroup sg = settings.getDefaultGroup();

    private final Setting<Boolean> playerInventory = sg.add(new BoolSetting.Builder()
        .name("player-inventory").description("Include your inventory.").defaultValue(false).build());

    private final Setting<Boolean> emptySlots = sg.add(new BoolSetting.Builder()
        .name("empty-slots").description("Include empty slots.").defaultValue(false).build());

    public UiExport() {
        super(Addon.CATEGORY, "ui-export", "Adds a JSON export button to chest and menu screens.");
    }

    public void export(AbstractContainerMenu menu, Component title) {
        JsonObject root = new JsonObject();
        String server = Utils.getFileWorldName();
        root.addProperty("server", server);
        root.addProperty("ui_name", title.getString());
        root.addProperty("container_id", menu.containerId);
        try {
            root.addProperty("menu_type", String.valueOf(BuiltInRegistries.MENU.getKey(menu.getType())));
        } catch (UnsupportedOperationException e) {
            root.addProperty("menu_type", "unknown");
        }

        JsonArray slots = new JsonArray();
        for (Slot slot : menu.slots) {
            boolean own = slot.container instanceof Inventory;
            ItemStack stack = slot.getItem();
            if ((own && !playerInventory.get()) || (stack.isEmpty() && !emptySlots.get())) continue;

            JsonObject o = new JsonObject();
            o.addProperty("slot", slot.index);
            o.addProperty("container_slot", slot.getContainerSlot());
            o.addProperty("player_inventory", own);
            o.addProperty("x", slot.x);
            o.addProperty("y", slot.y);
            o.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            o.addProperty("count", stack.getCount());
            if (!stack.isEmpty()) {
                o.addProperty("name", stack.getHoverName().getString());
                o.addProperty("max_stack", stack.getMaxStackSize());
                o.addProperty("damage", stack.getDamageValue());
                o.addProperty("max_damage", stack.getMaxDamage());
                var lore = stack.get(DataComponents.LORE);
                if (lore != null) {
                    JsonArray lines = new JsonArray();
                    for (Component line : lore.lines()) lines.add(line.getString());
                    o.add("lore", lines);
                }
                o.addProperty("components", stack.getComponentsPatch().toString());
            }
            slots.add(o);
        }
        root.add("slots", slots);

        String name = title.getString().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip();
        if (name.isEmpty() || name.startsWith(".")) name = "ui";
        if (name.length() > 50) name = name.substring(0, 50);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));

        try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("ui").resolve(server);
            Files.createDirectories(dir);
            Path file = dir.resolve(name + " " + stamp + ".json");
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root),
                StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            info(Component.literal("Exported " + slots.size() + " slots: " + file));
        } catch (IOException e) {
            warning("Could not write file: " + e.getMessage());
        }
    }
}
