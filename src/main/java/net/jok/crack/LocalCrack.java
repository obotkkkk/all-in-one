package net.jok.crack;

import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class LocalCrack extends Module {
    public enum WorldVersion {
        Vanilla_Spigot_1_18("normal"), Paper_1_18("paper");
        final String arg;
        WorldVersion(String arg) { this.arg = arg; }
    }

    private final SettingGroup sg = settings.getDefaultGroup();

    private final Setting<WorldVersion> worldVersion = sg.add(new EnumSetting.Builder<WorldVersion>()
        .name("world-version").description("Server type that generated the Nether (1.18 or newer).")
        .defaultValue(WorldVersion.Vanilla_Spigot_1_18).build());

    private final Setting<Integer> threads = sg.add(new IntSetting.Builder()
        .name("threads").description("CPU threads. Fewer means less lag but slower.")
        .defaultValue(Math.max(1, Runtime.getRuntime().availableProcessors() - 2))
        .range(1, Runtime.getRuntime().availableProcessors())
        .sliderRange(1, Runtime.getRuntime().availableProcessors()).build());

    private final Setting<String> binary = sg.add(new StringSetting.Builder()
        .name("cracker-path").description("Empty = <game dir>/oesf/nbc(.exe), downloaded from GitHub releases.")
        .defaultValue("").build());

    private volatile Process process;

    public LocalCrack() {
        super(Addon.CATEGORY, "local-crack", "Cracks the seed on this PC from bedrock.txt.");
    }

    @Override
    public void onActivate() {
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        Path exe = binary.get().isBlank()
            ? FabricLoader.getInstance().getGameDir().resolve("oesf").resolve(windows ? "nbc-windows.exe" : "nbc-linux")
            : Path.of(binary.get().trim());
        if (!Files.exists(exe) || !Files.exists(BedrockExport.file())) {
            warning("Missing " + (Files.exists(exe) ? BedrockExport.file() : exe));
            toggle();
            return;
        }
        exe.toFile().setExecutable(true);
        try {
            process = new ProcessBuilder(exe.toAbsolutePath().toString(), BedrockExport.file().toAbsolutePath().toString(),
                "--threads", String.valueOf(threads.get()), "--version", worldVersion.get().arg, "--interval", "30")
                .redirectErrorStream(true).start();
        } catch (IOException e) {
            warning("Could not start cracker: " + e.getMessage());
            toggle();
            return;
        }
        Process running = process;
        Thread reader = new Thread(() -> {
            try (BufferedReader in = running.inputReader(StandardCharsets.UTF_8)) {
                String line;
                while ((line = in.readLine()) != null) {
                    String text = line;
                    if (text.startsWith("SEED:")) {
                        Files.writeString(BedrockExport.file().resolveSibling("seed.txt"), text + "\n",
                            java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
                    }
                    mc.execute(() -> info(Component.literal(text)));
                }
            } catch (IOException e) {
                mc.execute(() -> warning("Cracker output lost: " + e.getMessage()));
            }
            mc.execute(() -> {
                if (process == running && isActive()) toggle();
            });
        }, "oesf-local-crack");
        reader.setDaemon(true);
        reader.start();
        Runtime.getRuntime().addShutdownHook(new Thread(running::destroy));
    }

    @Override
    public void onDeactivate() {
        if (process != null) process.destroy();
        process = null;
    }
}
