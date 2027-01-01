package com.nablzz.addons.test;

import com.nablzz.addons.Feature;
import com.nablzz.addons.Features;
import com.nablzz.addons.Report;
import com.nablzz.addons.flint.Config;
import com.nablzz.addons.flint.Time;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.util.function.BiConsumer;

/** The flint macro mines a field of real gravel at the place of the Gravel Mines, with a sidebar that says so. */
final class MineTest {
    private static final int TICKS = 400; // 20 seconds of game time

    private MineTest() {}

    static void run(ClientGameTestContext c, TestSingleplayerContext w, BiConsumer<Boolean, String> check) {
        for (String s : new String[]{"gamemode survival @a", "scoreboard objectives add sb dummy \"SKYBLOCK\"",
                "scoreboard objectives setdisplay sidebar sb", "scoreboard players set zone sb 1",
                "scoreboard players display name zone sb \"⏣ Gravel Mines\"",
                "effect give @a minecraft:resistance infinite 4 true",
                "item replace entity @a hotbar.0 with minecraft:netherite_shovel[enchantments={efficiency:5},custom_data={id:\"FLINT_SHOVEL\"}]"})
            w.getServer().runCommand(s);
        w.getServer().runCommand("tp @a -225 64 -312");
        c.waitTicks(60);
        Config.readStats = Config.sword = Config.maxPlayersOn = Config.minFlintOn = Config.checkPeople = false;
        Config.stayInLobby = true;
        var nanos = Time.nanos;
        // game time instead of the clock: the test runs its ticks as fast as it can
        long start = c.computeOnClient(mc -> mc.level.getGameTime());
        long base = nanos.getAsLong();
        Time.nanos = () -> {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return base + (level == null ? 0 : (level.getGameTime() - start) * 50_000_000L);
        };
        String part = System.getenv().getOrDefault("NABLZZ_TEST", "");
        // facing, cost of turning, stiffness, smooth
        String[] tries = {"", "true,18,2.5,1 false,18,2.5,1 true,18,2.5,1", "true,10,2.5,1 true,6,2.5,1 true,10,2.5,1", "false,10,2.5,1 false,6,2.5,1 false,10,2.5,1",
                "true,3,2.5,1 true,6,2.5,1 true,3,2.5,1", "true,10,3.2,1 true,6,3.2,1 true,18,3.2,1", "true,18,2.5,0 true,6,2.5,0 true,10,2.5,0"};
        if (part.length() == 5) {
            for (String t : tries[part.charAt(4) - '0'].split(" ")) {
                String[] v = t.split(",");
                System.setProperty("nx.facing", v[0]);
                System.setProperty("nx.turn", v[1]);
                System.setProperty("nx.margin", "0.5");
                System.setProperty("nx.stiff", v[2]);
                Config.instantMining = true;
                Config.smoothTurns = v[3].equals("1");
                System.out.println("[NABLZZ] TRY " + t + " = " + mine(c, w, check));
            }
            Time.nanos = nanos;
            return;
        }
        Config.instantMining = false;
        double fast = Config.mineTurnSpeed;
        Config.mineTurnSpeed = 260; // as it was in 3.1.1
        double before = mine(c, w, check);
        Config.mineTurnSpeed = fast;
        Config.instantMining = true;
        Config.smoothTurns = false;
        double snap = mine(c, w, check);
        Config.smoothTurns = true;
        c.runOnClient(mc -> mc.player.connection.sendCommand("flint record"));
        double now = mine(c, w, check);
        c.runOnClient(mc -> mc.player.connection.sendCommand("flint record"));
        c.waitTicks(2);
        recording(check, now);
        Time.nanos = nanos;
        System.out.println("[NABLZZ] gravel in " + TICKS / 20 + " s of game time: " + before + " the way of 3.1.1, " + now + " with instant mining and smooth turns, " + snap + " when it snaps");
        check.accept(now > 200, "the flint macro mines at least 10 blocks a second");
        check.accept(now > before * 1.3, "instant mining is clearly faster");
        if (now <= 200) System.out.println(c.computeOnClient(Report::build));
        w.getServer().runCommand("gamemode creative @a");
    }

    /** The recorder ran while the macro mined: the file must hold that. */
    private static void recording(BiConsumer<Boolean, String> check, double mined) {
        try (var files = java.nio.file.Files.list(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("nablzz-recordings"))) {
            var lines = java.nio.file.Files.readAllLines(files.max(java.util.Comparator.naturalOrder()).orElseThrow());
            long ticks = lines.stream().filter(l -> l.startsWith("T,")).count(), gone = lines.stream().filter(l -> l.startsWith("B,")).count();
            System.out.println("[NABLZZ]   recording: " + lines.size() + " lines, " + ticks + " ticks, " + gone + " blocks; " + lines.get(0) + " ... " + lines.getLast());
            check.accept(lines.get(0).startsWith("H,1,") && lines.getLast().startsWith("E,"), "the recording has a beginning and an end");
            check.accept(ticks >= TICKS && gone > mined * 0.7, "the recording holds the mining");
        } catch (java.io.IOException e) {
            check.accept(false, "the recording can be read: " + e);
        }
    }

    private static double mine(ClientGameTestContext c, TestSingleplayerContext w, BiConsumer<Boolean, String> check) {
        w.getServer().runCommand("fill -245 60 -332 -205 70 -292 minecraft:air");
        w.getServer().runCommand("fill -245 59 -332 -205 59 -292 minecraft:stone");
        w.getServer().runCommand("fill -243 60 -330 -207 62 -294 minecraft:gravel");
        w.getServer().runCommand("fill -227 60 -314 -223 63 -310 minecraft:air");
        w.getServer().runCommand("tp @a -224.5 60 -311.5");
        c.setScreen(() -> null);
        c.waitTicks(80);
        Feature f = Features.byId("flint");
        int full = gravel(c);
        double from = c.computeOnClient(mc -> f.sessionCounters().get("Gravel"));
        c.runOnClient(f::start);
        c.waitTicks(40 + TICKS / 2);
        c.takeScreenshot("flint-mining");
        c.waitTicks(TICKS / 2);
        System.out.println("[NABLZZ]   flint: " + c.computeOnClient(mc -> f.isRunning() + ", " + f.status()));
        System.out.println("[NABLZZ]   flint: " + c.computeOnClient(Report::build).lines().filter(l -> l.contains("aimed at")).findFirst().orElse("no numbers"));
        c.runOnClient(f::stop);
        c.waitTicks(20);
        int gone = full - gravel(c);
        double counted = c.computeOnClient(mc -> f.sessionCounters().get("Gravel")) - from;
        System.out.println("[NABLZZ]   flint: " + gone + " blocks are gone, it counted " + counted);
        check.accept(Math.abs(counted - gone) < gone * 0.15, "the flint counter is right");
        return gone;
    }

    private static int gravel(ClientGameTestContext c) {
        return c.computeOnClient(mc -> {
            int n = 0;
            for (var p : net.minecraft.core.BlockPos.betweenClosed(-245, 59, -332, -205, 70, -292))
                if (mc.level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.GRAVEL)) n++;
            return n;
        });
    }
}
