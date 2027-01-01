package com.nablzz.addons.test;

import com.nablzz.addons.Feature;
import com.nablzz.addons.Features;
import com.nablzz.addons.Report;
import com.nablzz.addons.flint.Config;
import com.nablzz.addons.flint.Time;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.zip.InflaterInputStream;

/**
 * The Gravel Mines as a recording of the owner mining there showed them (gravel, and where the feet were), with a server
 * that breaks gravel like Hypixel did in it: one touch is enough, it goes 3 ticks later together with 6 blocks around it,
 * nothing falls, and it is back after 35 seconds.
 */
final class MinesTest {
    private static final int TICKS = 1200, DELAY = 3, MORE = 6, BACK = 700, FLAGS = 2 | 16;

    private record Due(long tick, BlockPos pos) {}

    private static final List<BlockPos> gravel = new ArrayList<>(), feet = new ArrayList<>();
    private static final ArrayDeque<Due> hits = new ArrayDeque<>(), back = new ArrayDeque<>();
    private static final Random random = new Random(1);
    private static boolean on;
    private static long tick;
    private static int mined, touched;

    private MinesTest() {}

    private static void load() throws Exception {
        try (var in = MinesTest.class.getResourceAsStream("/mines.txt")) {
            String[] t = new String(in.readAllBytes()).split("\n"), at = t[0].split(" ");
            for (int k = 1; k <= 2; k++) {
                var out = new ByteArrayOutputStream();
                new InflaterInputStream(new java.io.ByteArrayInputStream(Base64.getDecoder().decode(t[k].trim()))).transferTo(out);
                byte[] b = out.toByteArray();
                for (int i = 0; i < b.length; i += 3)
                    (k == 1 ? gravel : feet).add(new BlockPos((b[i] & 255) + Integer.parseInt(at[0]), (b[i + 1] & 255) + Integer.parseInt(at[1]), (b[i + 2] & 255) + Integer.parseInt(at[2])));
            }
        }
    }

    private static void build(ServerLevel lv) {
        hits.clear();
        back.clear();
        mined = touched = 0;
        Set<BlockPos> g = new HashSet<>(gravel);
        for (BlockPos p : BlockPos.betweenClosed(-262, 60, -362, -168, 84, -285)) {
            var want = g.contains(p) ? Blocks.GRAVEL : p.getY() <= 64 ? Blocks.STONE : Blocks.AIR;
            if (!lv.getBlockState(p).is(want)) lv.setBlock(p.immutable(), want.defaultBlockState(), FLAGS);
        }
        for (BlockPos f : feet)
            for (int y = 65; y < f.getY(); y++) {
                BlockPos p = new BlockPos(f.getX(), y, f.getZ());
                if (!g.contains(p)) lv.setBlock(p, Blocks.STONE.defaultBlockState(), FLAGS);
            }
    }

    private static void serverTick(ServerLevel lv) {
        tick++;
        lv.getBlockTicks().clearArea(new BoundingBox(-270, 55, -370, -160, 90, -280)); // nothing falls
        while (!hits.isEmpty() && hits.peek().tick <= tick) {
            BlockPos at = hits.poll().pos;
            if (!lv.getBlockState(at).is(Blocks.GRAVEL)) continue;
            remove(lv, at);
            int left = MORE;
            for (int r = 1; r <= 2 && left > 0; r++) {
                List<BlockPos> near = new ArrayList<>();
                for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r)))
                    if (lv.getBlockState(p).is(Blocks.GRAVEL)) near.add(p.immutable());
                Collections.shuffle(near, random);
                for (BlockPos p : near) if (left-- > 0) remove(lv, p);
            }
        }
        for (int n = back.size(); n > 0 && back.peek().tick <= tick; n--) {
            Due d = back.poll();
            if (lv.players().stream().anyMatch(p -> p.blockPosition().distManhattan(d.pos) < 3)) back.add(new Due(tick + 40, d.pos));
            else lv.setBlock(d.pos, Blocks.GRAVEL.defaultBlockState(), FLAGS);
        }
    }

    private static void remove(ServerLevel lv, BlockPos p) {
        lv.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
        mined++;
        back.add(new Due(tick + BACK, p));
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext w, BiConsumer<Boolean, String> check, String[] tries) {
        try {
            load();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (on) serverTick(s.overworld());
        });
        AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> {
            if (on && level instanceof ServerLevel && level.getBlockState(pos).is(Blocks.GRAVEL)) {
                touched++;
                hits.add(new Due(tick + DELAY, pos.immutable()));
            }
            return InteractionResult.PASS;
        });
        for (String s : new String[]{"gamemode survival @a", "scoreboard objectives add sb dummy \"SKYBLOCK\"",
                "scoreboard objectives setdisplay sidebar sb", "scoreboard players set zone sb 1",
                "scoreboard players display name zone sb \"⏣ Gravel Mines\"",
                "effect give @a minecraft:resistance infinite 4 true", "effect give @a minecraft:mining_fatigue infinite 4 true",
                "effect give @a minecraft:saturation infinite 4 true",
                "item replace entity @a hotbar.0 with minecraft:netherite_shovel[custom_data={id:\"FLINT_SHOVEL\"}]"})
            w.getServer().runCommand(s);
        w.getServer().runCommand("tp @a -225 75 -332");
        c.waitTicks(60);
        Config.readStats = Config.sword = Config.maxPlayersOn = Config.minFlintOn = Config.checkPeople = false;
        Config.stayInLobby = true;
        Config.spread = 3; // what the macro read in that recording
        var nanos = Time.nanos;
        long start = c.computeOnClient(mc -> mc.level.getGameTime()), base = nanos.getAsLong();
        Time.nanos = () -> {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return base + (level == null ? 0 : (level.getGameTime() - start) * 50_000_000L);
        };
        on = true;
        for (String t : tries) {
            for (String kv : t.split(",")) if (kv.contains("=")) System.setProperty("nx." + kv.split("=")[0], kv.split("=")[1]);
            double rate = mine(c, w);
            System.out.println("[NABLZZ] TRY " + t + " = " + rate + " gravel a second");
            check.accept(rate > 20, "the macro mines at least 20 gravel a second in the rebuilt mines");
        }
        on = false;
        Time.nanos = nanos;
    }

    private static double mine(ClientGameTestContext c, TestSingleplayerContext w) {
        w.getServer().runOnServer(s -> build(s.overworld()));
        w.getServer().runCommand("tp @a -224.5 67 -331.5");
        c.setScreen(() -> null);
        c.waitTicks(60);
        Feature f = Features.byId("flint");
        c.runOnClient(f::start);
        c.waitTicks(40);
        int from = mined, touches = touched;
        StringBuilder way = new StringBuilder();
        for (int i = 0; i < TICKS / 60; i++) {
            c.waitTicks(60);
            way.append(c.computeOnClient(mc -> mc.player.blockPosition().toShortString().replace(" ", "") + "|" + (i(mc)))).append(' ');
        }
        double rate = Math.round((mined - from) * 200.0 / TICKS) / 10.0;
        System.out.println("[NABLZZ]   touches a second " + (touched - touches) * 20.0 / TICKS + ", way " + way);
        System.out.println("[NABLZZ]   " + c.computeOnClient(mc -> f.isRunning() + ", " + f.status()) + "; "
                + c.computeOnClient(Report::build).lines().filter(l -> l.contains("aimed at") || l.contains("plans, slowest")).toList());
        c.takeScreenshot("flint-mines");
        c.runOnClient(f::stop);
        c.waitTicks(20);
        return rate;
    }

    private static String i(net.minecraft.client.Minecraft mc) {
        return Features.byId("flint").status().replace(' ', '_');
    }
}
