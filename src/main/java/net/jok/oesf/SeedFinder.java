package net.jok.oesf;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.containers.WVerticalList;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.waypoints.Waypoint;
import meteordevelopment.meteorclient.systems.waypoints.Waypoints;
import meteordevelopment.meteorclient.utils.world.Dimension;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.*;

public class SeedFinder extends Module {
    public enum Mode { Structure, Biome }

    public enum Struct {
        Village(10387312, 34, 8, "plains meadow desert savanna snowy_plains taiga"),
        DesertPyramid(14357617, 32, 8, "desert"),
        Igloo(14357618, 32, 8, "snowy_plains snowy_taiga snowy_slopes"),
        JungleTemple(14357619, 32, 8, "jungle bamboo_jungle"),
        WitchHut(14357620, 32, 8, "swamp"),
        PillagerOutpost(165745296, 32, 8, "plains meadow cherry_grove desert savanna snowy_plains taiga grove jagged_peaks frozen_peaks stony_peaks snowy_slopes"),
        OceanMonument(10387313, 32, 5, "deep_ocean deep_cold_ocean deep_lukewarm_ocean deep_frozen_ocean"),
        WoodlandMansion(10387319, 80, 20, "dark_forest pale_garden"),
        OceanRuin(14357621, 20, 8, "ocean deep_ocean cold_ocean deep_cold_ocean frozen_ocean deep_frozen_ocean lukewarm_ocean deep_lukewarm_ocean warm_ocean"),
        Shipwreck(165745295, 24, 4, "ocean deep_ocean cold_ocean deep_cold_ocean frozen_ocean deep_frozen_ocean lukewarm_ocean deep_lukewarm_ocean warm_ocean beach snowy_beach"),
        TrailRuins(83469867, 34, 8, "taiga snowy_taiga old_growth_pine_taiga old_growth_spruce_taiga old_growth_birch_forest jungle"),
        AncientCity(20083232, 24, 8, "deep_dark"),
        TrialChambers(94251327, 34, 12, ""),
        RuinedPortal(34222645, 40, 15, ""),
        NetherFortress(30084232, 27, 4, ""),
        Bastion(30084232, 27, 4, "");

        final int salt, spacing, separation;
        final Set<String> biomes;

        Struct(int salt, int spacing, int separation, String biomes) {
            this.salt = salt;
            this.spacing = spacing;
            this.separation = separation;
            this.biomes = biomes.isEmpty() ? Set.of() : Set.of(biomes.split(" "));
        }

        boolean nether() { return this == NetherFortress || this == Bastion; }
    }

    public enum BiomeChoice {
        plains, sunflower_plains, forest, flower_forest, birch_forest, dark_forest, pale_garden, cherry_grove, meadow,
        taiga, old_growth_pine_taiga, old_growth_spruce_taiga, snowy_plains, ice_spikes, snowy_taiga, grove,
        jagged_peaks, frozen_peaks, stony_peaks, desert, savanna, badlands, eroded_badlands, wooded_badlands,
        jungle, bamboo_jungle, sparse_jungle, swamp, mangrove_swamp, mushroom_fields, warm_ocean, lukewarm_ocean,
        cold_ocean, frozen_ocean, deep_dark, lush_caves, dripstone_caves,
        nether_wastes, soul_sand_valley, crimson_forest, warped_forest, basalt_deltas;

        boolean nether() { return ordinal() >= nether_wastes.ordinal(); }

        int y() {
            if (this == deep_dark) return -51;
            if (this == lush_caves || this == dripstone_caves) return 0;
            if (this == jagged_peaks || this == frozen_peaks || this == stony_peaks) return 160;
            return 64;
        }
    }

    private final SettingGroup sg = settings.getDefaultGroup();

    private final Setting<String> seed = sg.add(new StringSetting.Builder()
        .name("seed").description("World seed (saved).").defaultValue("").build());

    private final Setting<Mode> mode = sg.add(new EnumSetting.Builder<Mode>()
        .name("mode").description("Search structures or biomes.").defaultValue(Mode.Structure).build());

    private final Setting<Struct> structure = sg.add(new EnumSetting.Builder<Struct>()
        .name("structure").description("Structure.").defaultValue(Struct.Village)
        .visible(() -> mode.get() == Mode.Structure).build());

    private final Setting<BiomeChoice> biome = sg.add(new EnumSetting.Builder<BiomeChoice>()
        .name("biome").description("Biome.").defaultValue(BiomeChoice.cherry_grove)
        .visible(() -> mode.get() == Mode.Biome).build());

    private final Setting<Integer> radius = sg.add(new IntSetting.Builder()
        .name("radius").description("Search radius in blocks.")
        .defaultValue(3000).range(500, 20000).sliderRange(500, 10000).build());

    private final Setting<Integer> results = sg.add(new IntSetting.Builder()
        .name("results").description("Number of results.").defaultValue(8).range(1, 30).sliderRange(1, 30).build());

    private record Hit(String name, int x, int y, int z, boolean nether, int distance) {}

    private interface BiomeAt { Holder<Biome> get(int x, int y, int z); }

    private HolderLookup.Provider lookup;
    private final List<Hit> hits = new ArrayList<>();
    private volatile boolean busy;

    public SeedFinder() {
        super(Addon.CATEGORY, "seed-finder", "Finds structures and biomes from a seed.");
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WVerticalList list = theme.verticalList();
        WButton button = list.add(theme.button("Search")).widget();
        WTable table = list.add(theme.table()).widget();
        button.action = () -> search(theme, table);
        fill(theme, table);
        return list;
    }

    private void fill(GuiTheme theme, WTable table) {
        table.clear();
        for (Hit hit : hits) {
            table.add(theme.label(hit.name()));
            table.add(theme.label("X " + hit.x() + "  Z " + hit.z() + (hit.nether() ? " (Nether)" : "")));
            table.add(theme.label(hit.distance() + " m"));
            WButton add = table.add(theme.button("+ Waypoint")).widget();
            add.action = () -> {
                Waypoints.get().add(new Waypoint.Builder()
                    .name(hit.name() + " " + hit.x() + " " + hit.z())
                    .pos(new BlockPos(hit.x(), hit.y(), hit.z()))
                    .dimension(hit.nether() ? Dimension.Nether : Dimension.Overworld)
                    .build());
                info(Component.literal("Waypoint added: " + hit.name()));
            };
            table.row();
        }
    }

    private void search(GuiTheme theme, WTable table) {
        if (mc.player == null || mc.level == null || busy) return;
        String text = seed.get().trim();
        if (text.isEmpty()) {
            warning("Enter a seed in the settings.");
            return;
        }
        long value;
        try {
            value = Long.parseLong(text);
        } catch (NumberFormatException e) {
            value = text.hashCode();
        }

        // Read everything from the game on the client thread, compute on another
        long s = value;
        Mode m = mode.get();
        Struct st = structure.get();
        BiomeChoice bc = biome.get();
        int r = radius.get(), max = results.get();
        boolean nether = m == Mode.Structure ? st.nether() : bc.nether();
        boolean inNether = mc.level.dimension() == Level.NETHER;
        double px = mc.player.getX(), pz = mc.player.getZ();
        if (nether && !inNether) { px /= 8; pz /= 8; }
        if (!nether && inNether) { px *= 8; pz *= 8; }
        int ox = (int) px, oz = (int) pz;

        busy = true;
        info(Component.literal("Searching..."));
        Thread thread = new Thread(() -> {
            try {
                BiomeAt at = sampler(s, nether);
                List<Hit> found = m == Mode.Structure ? structures(s, st, at, ox, oz, r) : biomes(bc, at, ox, oz, r);
                found.sort(Comparator.comparingInt(Hit::distance));
                mc.execute(() -> {
                    hits.clear();
                    hits.addAll(found.subList(0, Math.min(max, found.size())));
                    fill(theme, table);
                    info(Component.literal("Found " + found.size() + " results."));
                    for (Hit h : hits) info(Component.literal(h.name() + ": " + h.x() + " " + h.z() + " (" + h.distance() + " m)"));
                });
            } catch (Throwable e) {
                meteordevelopment.meteorclient.MeteorClient.LOG.error("seed-finder", e);
                mc.execute(() -> warning("Error: " + e));
            } finally {
                busy = false;
            }
        }, "oesf-seed-finder");
        thread.setDaemon(true);
        thread.start();
    }

    private BiomeAt sampler(long s, boolean nether) {
        if (lookup == null) lookup = VanillaRegistries.createLookup();
        var preset = lookup.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
            .getOrThrow(nether ? MultiNoiseBiomeSourceParameterLists.NETHER : MultiNoiseBiomeSourceParameterLists.OVERWORLD);
        MultiNoiseBiomeSource source = MultiNoiseBiomeSource.createFromPreset(preset);
        NoiseGeneratorSettings generator = lookup.lookupOrThrow(Registries.NOISE_SETTINGS)
            .getOrThrow(nether ? NoiseGeneratorSettings.NETHER : NoiseGeneratorSettings.OVERWORLD).value();
        RandomState state = RandomState.create(generator, lookup.lookupOrThrow(Registries.NOISE), s);
        return (x, y, z) -> source.getNoiseBiome(x >> 2, y >> 2, z >> 2, state.sampler());
    }

    private static boolean is(Holder<Biome> holder, String id) {
        return holder.is(ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace(id)));
    }

    private static List<Hit> biomes(BiomeChoice choice, BiomeAt at, int ox, int oz, int radius) {
        List<Hit> found = new ArrayList<>();
        int step = 64;
        for (int dx = -radius; dx <= radius; dx += step) {
            for (int dz = -radius; dz <= radius; dz += step) {
                int x = ox + dx, z = oz + dz, dist = (int) Math.hypot(dx, dz);
                if (dist <= radius && is(at.get(x, choice.y(), z), choice.name())) {
                    found.add(new Hit(choice.name(), x, choice.y(), z, choice.nether(), dist));
                }
            }
        }
        // Keep one point per area, nearest first
        found.sort(Comparator.comparingInt(Hit::distance));
        List<Hit> spread = new ArrayList<>();
        for (Hit h : found) {
            if (spread.stream().noneMatch(o -> Math.hypot(o.x() - h.x(), o.z() - h.z()) < 400)) spread.add(h);
            if (spread.size() >= 30) break;
        }
        return spread;
    }

    private static List<Hit> structures(long seed, Struct st, BiomeAt at, int ox, int oz, int radius) {
        List<Hit> found = new ArrayList<>();
        int size = st.spacing * 16;
        for (int rx = Math.floorDiv(ox - radius, size); rx <= Math.floorDiv(ox + radius, size); rx++) {
            for (int rz = Math.floorDiv(oz - radius, size); rz <= Math.floorDiv(oz + radius, size); rz++) {
                int[] c = candidate(seed, st, rx, rz);
                int x = c[0] * 16 + 8, z = c[1] * 16 + 8;
                int dist = (int) Math.hypot(x - ox, z - oz);
                if (dist <= radius && valid(seed, st, c[0], c[1], at)) {
                    found.add(new Hit(st.name(), x, st == Struct.AncientCity ? -51 : 64, z, st.nether(), dist));
                }
            }
        }
        return found;
    }

    private static int[] candidate(long seed, Struct st, int rx, int rz) {
        Random random = new Random(rx * 341873128712L + rz * 132897987541L + seed + st.salt);
        int bound = st.spacing - st.separation;
        int x, z;
        if (st == Struct.OceanMonument || st == Struct.WoodlandMansion) {
            x = (random.nextInt(bound) + random.nextInt(bound)) / 2;
            z = (random.nextInt(bound) + random.nextInt(bound)) / 2;
        } else {
            x = random.nextInt(bound);
            z = random.nextInt(bound);
        }
        return new int[]{rx * st.spacing + x, rz * st.spacing + z};
    }

    private static boolean valid(long seed, Struct st, int cx, int cz, BiomeAt at) {
        int x = cx * 16 + 8, z = cz * 16 + 8;

        if (st.nether()) {
            Random random = new Random(seed);
            long a = random.nextLong(), b = random.nextLong();
            random.setSeed(cx * a ^ cz * b ^ seed);
            boolean bastion = random.nextInt(5) >= 2 && !is(at.get(x, 64, z), "basalt_deltas");
            return bastion == (st == Struct.Bastion);
        }

        if (st == Struct.PillagerOutpost) {
            Random random = new Random((long) ((cx >> 4) ^ (cz >> 4) << 4) ^ seed);
            random.nextInt();
            if (random.nextInt(5) != 0) return false;
            // No outposts within 10 chunks of a village candidate
            Struct v = Struct.Village;
            for (int rx = Math.floorDiv(cx - 10, v.spacing); rx <= Math.floorDiv(cx + 10, v.spacing); rx++) {
                for (int rz = Math.floorDiv(cz - 10, v.spacing); rz <= Math.floorDiv(cz + 10, v.spacing); rz++) {
                    int[] c = candidate(seed, v, rx, rz);
                    if (Math.abs(c[0] - cx) <= 10 && Math.abs(c[1] - cz) <= 10) return false;
                }
            }
        }

        if (st == Struct.TrialChambers) return !is(at.get(x, -30, z), "deep_dark");
        if (st.biomes.isEmpty()) return true;

        Holder<Biome> here = at.get(x, st == Struct.AncientCity ? -51 : 64, z);
        return st.biomes.stream().anyMatch(id -> is(here, id));
    }
}
