package com.nablzz.addons.flint;

import com.nablzz.addons.Updater;
import com.nablzz.addons.flint.logic.RecordingText;
import com.nablzz.addons.flint.path.Pos;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Writes down how the player mines, once per tick: position, view, keys and the gravel nearby. It is for finding out in
 * which order and from where to mine. No names, chat or server go into the file. Lines: {@link RecordingText}.
 */
final class Recorder {
    private Recorder() {}

    private static final int NEAR = 7, FORGET = 10, FLUSH_TICKS = 20;
    private static final long MAX_MS = 30 * 60_000;
    private static final String FOLDER = "nablzz-recordings";
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** Null while nothing is recorded. */
    private static BufferedWriter out;
    private static Path file;
    private static ClientLevel level;
    private static final Set<Pos> known = new HashSet<>();
    private static String item;
    private static long startMs;
    private static int ticks, attackTicks, gone;

    static boolean running() {
        return out != null;
    }

    static Path lastFile() {
        return file;
    }

    static String status() {
        if (running()) return "recording " + Hud.clock(ms()) + ", " + gone + " gravel";
        return file == null ? "not recording" : "saved " + file.getFileName();
    }

    static void toggle(Minecraft mc) {
        if (running()) stop(null);
        else start(mc);
    }

    private static void start(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            Chat.msg("Join the game first, then record.");
            return;
        }
        try {
            Files.createDirectories(folder());
            Path f = folder().resolve("flint-" + LocalDateTime.now().format(NAME) + ".txt");
            out = Files.newBufferedWriter(f);
            file = f;
            level = mc.level;
            known.clear();
            item = null;
            startMs = Time.millis();
            ticks = attackTicks = gone = 0;
            line(RecordingText.header(Updater.currentVersion(), Config.spread, Config.fortune, Config.speed, Config.reach));
            Chat.msg("Recording how you mine. Mine like you normally do, then stop it.");
        } catch (IOException e) {
            failed(e);
        }
    }

    /** Ends and saves the recording. {@code why} is null when the player asked for it. */
    static void stop(String why) {
        if (!running()) return;
        long ms = ms();
        try {
            line(RecordingText.end(ms, ticks, gone));
            out.close();
        } catch (IOException e) {
            failed(e);
            return;
        }
        reset();
        double perSecond = attackTicks == 0 ? 0 : gone * 20.0 / attackTicks;
        Chat.msg("Recording saved" + (why == null ? "" : " (" + why + ")") + ": " + Hud.clock(ms) + ", " + gone + " gravel, "
                + String.format(Locale.ROOT, "%.1f", perSecond) + " per second while mining. File: config/" + FOLDER + "/" + file.getFileName());
    }

    private static void failed(IOException e) {
        try {
            if (out != null) out.close();
        } catch (IOException ignored) {
            // the first error is the one that matters
        }
        reset();
        Chat.msg("Recording stopped, the file could not be written: " + e.getMessage());
    }

    private static void reset() {
        out = null;
        level = null;
        known.clear();
    }

    static void tick(Minecraft mc) {
        if (!running()) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level != level) stop("you left the world");
        else if (ms() >= MAX_MS) stop("30 minutes are the most");
        else try {
            long ms = ms();
            item(ms, p.getMainHandItem());
            scan(ms, p.blockPosition());
            sample(ms, mc, p);
            if (++ticks % FLUSH_TICKS == 0) out.flush();
        } catch (IOException e) {
            failed(e);
        }
    }

    private static void item(long ms, ItemStack st) throws IOException {
        String id = Items.id(st);
        if (id.isEmpty()) id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        if (id.equals(item)) return;
        item = id;
        line(RecordingText.item(ms, id));
    }

    /** Gravel that came into view and gravel that is gone. */
    private static void scan(long ms, BlockPos feet) throws IOException {
        int px = feet.getX(), py = feet.getY(), pz = feet.getZ();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = px - NEAR; x <= px + NEAR; x++)
            for (int y = py - NEAR; y <= py + NEAR; y++)
                for (int z = pz - NEAR; z <= pz + NEAR; z++) {
                    at.set(x, y, z);
                    Pos b = new Pos(x, y, z);
                    if (gravel(at)) {
                        if (known.add(b)) line(RecordingText.appeared(ms, b));
                    } else if (known.contains(b) && level.isLoaded(at)) {
                        known.remove(b);
                        gone++;
                        line(RecordingText.broken(ms, b));
                    }
                }
        known.removeIf(b -> Math.max(Math.abs(b.x() - px), Math.max(Math.abs(b.y() - py), Math.abs(b.z() - pz))) > FORGET);
    }

    private static void sample(long ms, Minecraft mc, LocalPlayer p) throws IOException {
        int keys = keys(mc, p);
        if ((keys & RecordingText.ATTACK) != 0) attackTicks++;
        HitResult hit = p.pick(p.blockInteractionRange(), 1, false);
        BlockPos b = hit instanceof BlockHitResult h && hit.getType() == HitResult.Type.BLOCK ? h.getBlockPos() : null;
        line(RecordingText.tick(ms, p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), keys,
                b == null ? null : new Pos(b.getX(), b.getY(), b.getZ()), b != null && gravel(b)));
    }

    private static int keys(Minecraft mc, LocalPlayer p) {
        Options o = mc.options;
        return bit(o.keyAttack, RecordingText.ATTACK) | bit(o.keyUse, RecordingText.USE)
                | bit(o.keyUp, RecordingText.FORWARD) | bit(o.keyDown, RecordingText.BACK)
                | bit(o.keyLeft, RecordingText.LEFT) | bit(o.keyRight, RecordingText.RIGHT)
                | bit(o.keyJump, RecordingText.JUMP) | bit(o.keySprint, RecordingText.SPRINT) | bit(o.keyShift, RecordingText.SNEAK)
                | (p.onGround() ? RecordingText.ON_GROUND : 0)
                | (Macro.INSTANCE.running() ? RecordingText.MACRO : 0)
                | (mc.gui.screen() != null ? RecordingText.SCREEN : 0);
    }

    private static int bit(KeyMapping k, int bit) {
        return k.isDown() ? bit : 0;
    }

    private static boolean gravel(BlockPos b) {
        return level.getBlockState(b).is(Blocks.GRAVEL);
    }

    private static void line(String s) throws IOException {
        out.write(s);
        out.write('\n');
    }

    private static long ms() {
        return Time.millis() - startMs;
    }

    private static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve(FOLDER);
    }

    static void openFolder() {
        Path dir = folder().toAbsolutePath();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            Files.createDirectories(dir);
            new ProcessBuilder(os.contains("win") ? "explorer.exe" : os.contains("mac") ? "open" : "xdg-open", dir.toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            Chat.msg("Opened the recordings folder.");
        } catch (IOException e) {
            Chat.msg("Could not open the folder, it is here: " + dir);
        }
    }
}
