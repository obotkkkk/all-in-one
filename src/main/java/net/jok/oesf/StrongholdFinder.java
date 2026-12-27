package net.jok.oesf;

import meteordevelopment.meteorclient.events.entity.EntityAddedEvent;
import meteordevelopment.meteorclient.events.entity.player.InteractItemEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class StrongholdFinder extends Module {
    public enum ServerVersion {
        MODERN("1.19+", 0), OLD("1.18.2-", 8);
        private final String title;
        final int offset;
        ServerVersion(String title, int offset) { this.title = title; this.offset = offset; }
        @Override public String toString() { return title; }
    }

    private final SettingGroup sg = settings.getDefaultGroup();

    private final Setting<ServerVersion> serverVersion = sg.add(new EnumSetting.Builder<ServerVersion>()
        .name("server-version")
        .description("Real server version.")
        .defaultValue(ServerVersion.MODERN)
        .build());

    private final Setting<Integer> results = sg.add(new IntSetting.Builder()
        .name("results")
        .description("Number of results.")
        .defaultValue(5)
        .range(1, 10)
        .sliderRange(1, 10)
        .build());

    private static final int SAMPLE_TICKS = 80;
    private static final int MATCH_TICKS = 40;

    private Vec3 throwPos, firstPos;
    private Entity eye;
    private int throwTicks, eyeTicks;

    public StrongholdFinder() {
        super(Addon.CATEGORY, "one-eye-stronghold", "Finds strongholds with one eye.");
    }

    @Override
    public void onActivate() { reset(); }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) { reset(); }

    private void reset() {
        throwPos = null;
        eye = null;
    }

    @EventHandler
    private void onUseItem(InteractItemEvent event) {
        if (mc.player == null || eye != null) return;
        if (!mc.player.getItemInHand(event.hand).is(Items.ENDER_EYE)) return;
        throwPos = mc.player.getEyePosition();
        throwTicks = 0;
    }

    @EventHandler
    private void onEntityAdded(EntityAddedEvent event) {
        if (throwPos == null || !(event.entity instanceof EyeOfEnder)) return;
        if (event.entity.position().distanceToSqr(throwPos) > 16) return;
        eye = event.entity;
        firstPos = eye.position();
        eyeTicks = 0;
        throwPos = null;
        info(Component.literal("Eye caught, wait 4 seconds..."));
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (throwPos != null && ++throwTicks > MATCH_TICKS) {
            throwPos = null;
            warning("No Eye of Ender appeared.");
        }
        if (eye != null && ++eyeTicks >= SAMPLE_TICKS) {
            Vec3 last = eye.position();
            eye = null;
            find(firstPos, last);
        }
    }

    private record Candidate(int x, int z, double error) {}

    private void find(Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dz = b.z - a.z;
        if (Math.hypot(dx, dz) < 1) {
            warning("The eye barely moved sideways, move away and throw again.");
            return;
        }

        // Step along the dominant axis, one chunk at a time
        boolean swap = Math.abs(dz) > Math.abs(dx);
        double x0 = swap ? a.z : a.x, z0 = swap ? a.x : a.z;
        double major = swap ? dz : dx, minor = swap ? dx : dz;
        double slope = minor / major;
        int sign = major < 0 ? -1 : 1;
        int offset = serverVersion.get().offset;
        int start = Math.floorDiv((int) Math.floor(x0), 16);

        List<Candidate> found = new ArrayList<>();
        boolean entered = false;
        for (int i = 0; i < 2000; i++) {
            int x = (start + i * sign) * 16 + offset;
            if ((x - x0) * sign < 0) continue;
            double z = (x - x0) * slope + z0;
            if (!inRing(x, z)) {
                if (entered) break;
                continue;
            }
            entered = true;
            int gridZ = (int) Math.round((z - offset) / 16) * 16 + offset;
            // Stairwell is at block 4 of the chunk
            int tx = x - offset + 4, tz = gridZ - offset + 4;
            found.add(new Candidate(swap ? tz : tx, swap ? tx : tz, Math.max(Math.abs(gridZ - z), 0.001)));
        }

        if (found.isEmpty()) {
            warning("The path crosses no stronghold ring.");
            return;
        }
        found.sort(Comparator.comparingDouble(Candidate::error));

        info(Component.literal("Results (click to copy):"));
        for (int i = 0; i < Math.min(results.get(), found.size()); i++) {
            Candidate c = found.get(i);
            int accuracy = (int) (1 / c.error());
            String coords = c.x() + " ~ " + c.z();
            String text = String.format("X: %d Z: %d (Nether: %d %d) %s: %d",
                c.x(), c.z(), Math.floorDiv(c.x(), 8), Math.floorDiv(c.z(), 8),
                "accuracy", accuracy);
            info(Component.literal(text).withStyle(style -> style
                .withColor(accuracy > 2 ? 0x55FF55 : 0xFFAA00)
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to copy")))
                .withClickEvent(new ClickEvent.CopyToClipboard(coords))));
        }
    }

    private static boolean inRing(double x, double z) {
        double d = Math.round(Math.hypot(x, z));
        return d < 21248 ? (d + 240) % 3072 > 1504 : d < 24336;
    }
}
