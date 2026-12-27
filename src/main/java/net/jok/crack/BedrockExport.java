package net.jok.crack;

import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

public class BedrockExport extends Module {
    private final SettingGroup sg = settings.getDefaultGroup();

    private final Setting<String> colabUrl = sg.add(new StringSetting.Builder()
        .name("colab-url").description("Cracking notebook link.")
        .defaultValue("https://colab.research.google.com/github/obotkkkk/all-in-one/blob/crack-seed/colab/crack.ipynb")
        .build());

    public BedrockExport() {
        super(Addon.CATEGORY, "bedrock-export", "Scans Nether bedrock and saves bedrock.txt.");
    }

    @Override
    public void onActivate() {
        export();
        toggle();
    }

    static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("oesf").resolve("bedrock.txt");
    }

    private void export() {
        if (mc.level == null || mc.player == null) return;
        if (mc.level.dimension() != Level.NETHER) {
            warning("You must be in the Nether.");
            return;
        }
        int cx = mc.player.blockPosition().getX() >> 4, cz = mc.player.blockPosition().getZ() >> 4;
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (int[] o : new int[][]{{0, 0}, {1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
            int chunkX = cx + o[0], chunkZ = cz + o[1];
            if (!mc.level.hasChunk(chunkX, chunkZ)) {
                warning("Chunks are not loaded yet, try again.");
                return;
            }
            for (int x = chunkX * 16; x < chunkX * 16 + 16; x++) {
                for (int z = chunkZ * 16; z < chunkZ * 16 + 16; z++) {
                    for (int y : new int[]{4, 123}) {
                        if (mc.level.getBlockState(new BlockPos(x, y, z)).is(Blocks.BEDROCK)) {
                            out.append(x).append(' ').append(y).append(' ').append(z).append(" Bedrock\n");
                            count++;
                        }
                    }
                }
            }
        }
        if (count < 40) {
            warning("Not enough bedrock, move and try again.");
            return;
        }
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), out);
        } catch (IOException e) {
            warning("Could not write file: " + e.getMessage());
            return;
        }
        info(Component.literal("Saved " + count + " blocks."));
        link("[1] Open bedrock folder", new ClickEvent.OpenFile(file().getParent().toAbsolutePath().toString()));
        try {
            link("[2] Open Colab cracker", new ClickEvent.OpenUrl(URI.create(colabUrl.get().trim())));
        } catch (IllegalArgumentException e) {
            warning("Invalid colab-url.");
        }
    }

    private void link(String text, ClickEvent click) {
        info(Component.literal(text).withStyle(style -> style
            .withColor(ChatFormatting.AQUA).withUnderlined(true).withClickEvent(click)));
    }
}
