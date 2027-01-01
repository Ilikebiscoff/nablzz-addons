package com.nablzz.addons.flint;

import com.nablzz.addons.flint.logic.AimPoint;
import com.nablzz.addons.flint.logic.Mined;
import com.nablzz.addons.flint.logic.Spread;
import com.nablzz.addons.flint.logic.TargetScore;
import com.nablzz.addons.flint.path.Pos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mines gravel by looking at it: picks a visible block, turns to it, and holds the attack key while the crosshair is
 * really on gravel. The game does the digging; nothing here talks to the server.
 */
final class Miner {
    private static final long GIVE_UP_MS = 3000, SKIP_MS = 15_000;
    /** How many of the best blocks get a line-of-sight check before settling. */
    private static final int CHECKS = 14;

    /** How far from the edge of a block to aim. */
    private static final double SMOOTH_MARGIN = 0.25, SNAP_MARGIN = 0.08;

    /** Places on a side to look at, from its middle: the middle first, then towards the corners. */
    private static final double[][] ON_SIDE = {{0, 0}, {0.28, 0.28}, {-0.28, 0.28}, {0.28, -0.28}, {-0.28, -0.28}};

    private final Aim aim;
    private final Map<Pos, Long> skip = new HashMap<>();
    /** Gravel in a box around where we stood a moment ago, to see how much of it went. */
    private BlockPos boxAt;
    private int boxGravel;
    private long boxSince;
    private static final int BOX = 6;
    private final Mined mined = new Mined();
    private Pos target;
    private Vec3 point;
    private long since, digSince;
    private int inReach;
    /** Ticks the game itself waits after a broken block; holding the key through them digs nothing. */
    private int pauseLeft;
    private static final int PAUSE = 4;

    // statistics
    int targets, blocks, gaveUp;
    /** Ticks spent turning to a block, digging, and with nothing in reach. */
    private int turning, digging, walking;
    private double breakMs;
    private String became = "nothing broken yet";

    Miner(Aim aim) {
        this.aim = aim;
    }

    void reset() {
        target = null;
        boxAt = null;
        mined.clear();
        skip.clear();
        inReach = pauseLeft = 0;
    }

    Pos target() {
        return target;
    }

    /** Visible gravel in reach at the last look. */
    int inReach() {
        return inReach;
    }

    /** True while a block is partly broken. */
    boolean busy() {
        return target != null && digSince != 0;
    }

    String stats() {
        return targets + " aimed at, " + blocks + " gone, " + String.format("%.2f", targets == 0 ? 0 : (double) blocks / targets)
                + " per block mined (spread " + (int) Config.spread + " expects " + Spread.blocksPerBreak(Config.spread) + "), "
                + Math.round(breakMs) + " ms per block, " + gaveUp + " given up; time: "
                + share(digging) + " digging, " + share(turning) + " turning, " + share(walking) + " nothing in reach; mined gravel becomes " + became;
    }

    private String share(int ticks) {
        return Math.round(100.0 * ticks / Math.max(1, digging + turning + walking)) + "%";
    }

    /** One tick. Returns true while there is gravel to look at. */
    boolean tick(Minecraft mc, LocalPlayer p, WorldView.Grid g, long now) {
        skip.values().removeIf(t -> now - t > SKIP_MS);
        mined.settle(q -> gravel(mc, q), now);
        count(mc, p, now);
        if (target != null) check(mc, p, now);
        if (target == null) pick(mc, p, g, now);
        if (target == null) {
            walking++;
            pauseLeft = 0;
            Keys.attack(mc.options, false);
            return false;
        }
        aim.lookAt(p, point);
        // mc.hitResult is from the last tick; this is what the game will find under the crosshair in this one
        HitResult ahead = p.pick(p.blockInteractionRange(), 1, false);
        boolean onBlock = ahead.getType() == HitResult.Type.BLOCK;
        boolean dig = onBlock && allowed(mc, p, ((BlockHitResult) ahead).getBlockPos());
        if (dig && digSince == 0) digSince = now;
        // like a hand that stays on the button between two blocks: the game waits a moment then anyway
        boolean hold = pauseLeft > 0 && onBlock && mc.options.keyAttack.isDown() && !mc.gameMode.isDestroying();
        if (pauseLeft > 0) pauseLeft--;
        if (dig) digging++;
        else turning++;
        Keys.attack(mc.options, dig || hold);
        // The game hits the block in this tick, before the camera moves. With instant mining that is enough, so the camera
        // can already go to the next one and hit that in the next tick.
        if (dig && instant(now) && target.equals(pos(((BlockHitResult) ahead).getBlockPos()))) {
            leave(mc, now);
            pick(mc, p, g, now);
            if (target != null) aim.lookAt(p, point);
        }
        return true;
    }

    void stop(Minecraft mc) {
        target = null;
        Keys.attack(mc.options, false);
    }

    /** The crosshair may pass over other gravel on the way; digging that is fine, except the ground we stand on. */
    private boolean allowed(Minecraft mc, LocalPlayer p, BlockPos b) {
        if (!mc.level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.GRAVEL)) return false;
        return b.getX() == target.x() && b.getY() == target.y() && b.getZ() == target.z() || b.getY() >= p.blockPosition().getY();
    }

    /** One hit is taken as enough, unless the blocks turn out to stay. */
    boolean instant(long now) {
        return Config.instantMining && mined.instantWorks(now);
    }

    private static Pos pos(BlockPos b) {
        return new Pos(b.getX(), b.getY(), b.getZ());
    }

    private static boolean gravel(Minecraft mc, Pos b) {
        return mc.level.getBlockState(new BlockPos(b.x(), b.y(), b.z())).is(net.minecraft.world.level.block.Blocks.GRAVEL);
    }

    /** The target was hit and counts as broken. */
    private void leave(Minecraft mc, long now) {
        targets++;
        if (!gravel(mc, target.offset(0, 1, 0))) mined.hit(target, now);
        skip.put(target, now - SKIP_MS + Mined.WAIT_MS + 100); // if it is still there then, it is mined again
        breakMs = breakMs == 0 ? now - since : breakMs * 0.9 + (now - since) * 0.1;
        target = null;
    }

    private void check(Minecraft mc, LocalPlayer p, long now) {
        if (!gravel(mc, target)) {
            if (digSince != 0) {
                targets++;
                breakMs = breakMs == 0 ? now - digSince : breakMs * 0.9 + (now - digSince) * 0.1;
                pauseLeft = Config.quickMining && !instant(now) ? PAUSE : 0; // the game does not wait after an instant break
                became = mc.level.getBlockState(new BlockPos(target.x(), target.y(), target.z())).getBlock().getName().getString();
            }
            target = null;
        } else if (now - (digSince != 0 ? digSince : since) > GIVE_UP_MS) {
            skip.put(target, now);
            gaveUp++;
            target = null;
        } else if (p.getEyePosition().distanceTo(point) > Config.reach + 0.25 || !visible(mc, p, target, point)) {
            Vec3 again = visiblePoint(mc, p, target);
            if (again == null) target = null; // walked past it
            else point = again;
        }
    }

    private void pick(Minecraft mc, LocalPlayer p, WorldView.Grid g, long now) {
        record Scored(Pos pos, double score) {}
        Vec3 eye = p.getEyePosition(), look = p.getViewVector(1);
        int feet = p.blockPosition().getY(), r = (int) Math.ceil(Config.reach) + 1;
        BlockPos c = BlockPos.containing(eye);
        List<Scored> list = new ArrayList<>();
        for (int x = c.getX() - r; x <= c.getX() + r; x++)
            for (int y = c.getY() - r; y <= c.getY() + r; y++)
                for (int z = c.getZ() - r; z <= c.getZ() + r; z++) {
                    if (!g.gravel(x, y, z) || !g.exposed(x, y, z)) continue;
                    Pos b = new Pos(x, y, z);
                    double dx = x + 0.5 - eye.x, dy = y + 0.5 - eye.y, dz = z + 0.5 - eye.z;
                    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (dist > Config.reach + 0.4 || skip.containsKey(b) || underFeet(p, b)) continue;
                    int above = 0;
                    while (above < 4 && g.gravel(x, y + 1 + above, z)) above++;
                    int near = Spread.neighbours(b, q -> g.gravel(q.x(), q.y(), q.z()));
                    double angle = Math.max(0, TargetScore.angle(look.x, look.y, look.z, dx, dy, dz)
                            - Math.toDegrees(Math.atan2(Double.parseDouble(System.getProperty("nx.edge", "0")), dist))); // to its edge, not its middle
                    list.add(new Scored(b, TargetScore.score(new TargetScore.Candidate(angle, dist, above, near, y < feet), Config.spread, Config.quickMining)));
                }
        list.sort(Comparator.comparingDouble(Scored::score).reversed());
        inReach = 0;
        // gravel already under the crosshair needs no turn at all
        HitResult seen = Config.quickMining ? p.pick(Config.reach, 1, false) : null;
        BlockHitResult hit = seen instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK ? h : null;
        Pos under = hit == null ? null : new Pos(hit.getBlockPos().getX(), hit.getBlockPos().getY(), hit.getBlockPos().getZ());
        for (int i = 0; i < Math.min(CHECKS, list.size()); i++) {
            Pos b = list.get(i).pos();
            Vec3 at = !gravel(mc, b) ? null : under != null && b.equals(under) ? hit.getLocation() : visiblePoint(mc, p, b);
            if (at == null) continue;
            inReach++;
            if (target != null) continue;
            target = b;
            point = at;
            since = now;
            digSince = 0;
        }
        if (list.size() > CHECKS) inReach += (list.size() - CHECKS) / 2; // a fair guess for the ones not checked
    }

    private static boolean underFeet(LocalPlayer p, Pos b) {
        return b.y() < p.blockPosition().getY() && Math.abs(b.x() + 0.5 - p.getX()) < 0.9 && Math.abs(b.z() + 0.5 - p.getZ()) < 0.9;
    }

    private void count(Minecraft mc, LocalPlayer p, long now) {
        if (boxAt != null && now - boxSince < 500) return;
        if (boxAt != null) blocks += mined.mined(boxGravel, gravelAround(mc, boxAt));
        boxAt = p.blockPosition().immutable();
        boxGravel = gravelAround(mc, boxAt);
        boxSince = now;
    }

    private static int gravelAround(Minecraft mc, BlockPos at) {
        int n = 0;
        for (BlockPos b : BlockPos.betweenClosed(at.offset(-BOX, -BOX, -BOX), at.offset(BOX, BOX, BOX)))
            if (mc.level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.GRAVEL)) n++;
        return n;
    }

    private static boolean visible(Minecraft mc, LocalPlayer p, Pos b, Vec3 at) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = at.add(at.subtract(eye).normalize().scale(0.05));
        BlockHitResult hit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        BlockPos h = hit.getBlockPos();
        return hit.getType() == HitResult.Type.BLOCK && h.getX() == b.x() && h.getY() == b.y() && h.getZ() == b.z();
    }

    /** A point on the side that faces us most: its middle, or a place next to it, or null when the block is hidden or too far. */
    private Vec3 facingPoint(Minecraft mc, LocalPlayer p, Pos b) {
        Vec3 eye = p.getEyePosition();
        int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}};
        double cx = b.x() + 0.5, cy = b.y() + 0.5, cz = b.z() + 0.5;
        Vec3 best = null;
        double bestFacing = 0.05;
        for (int[] s : sides) {
            Vec3 mid = new Vec3(cx + s[0] * 0.5, cy + s[1] * 0.5, cz + s[2] * 0.5);
            Vec3 to = eye.subtract(mid);
            double facing = (to.x * s[0] + to.y * s[1] + to.z * s[2]) / Math.max(0.01, to.length());
            if (facing <= bestFacing) continue;
            for (double[] o : ON_SIDE) {
                Vec3 at = s[1] != 0 ? mid.add(o[0], 0, o[1]) : s[0] != 0 ? mid.add(0, o[0], o[1]) : mid.add(o[0], o[1], 0);
                if (eye.distanceTo(at) > Config.reach || !visible(mc, p, b, at)) continue;
                best = at;
                bestFacing = facing;
                break;
            }
        }
        return best;
    }

    /** The place on the block that needs the smallest turn, or null when the block is hidden or too far. */
    private Vec3 visiblePoint(Minecraft mc, LocalPlayer p, Pos b) {
        Vec3 eye = p.getEyePosition(), view = p.getViewVector(1);
        double[] look = {view.x, view.y, view.z}, c = {b.x() + 0.5 - eye.x, b.y() + 0.5 - eye.y, b.z() + 0.5 - eye.z};
        if (Boolean.getBoolean("nx.facing")) return facingPoint(mc, p, b);
        // a smooth turn slows down towards its end, so it aims a little further in and crosses the edge at speed
        double margin = Double.parseDouble(System.getProperty("nx.margin", "0.4"));
        Vec3 best = null;
        double least = 1000;
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(c[axis]) < 0.55) continue; // both sides along this axis are edge on or turned away
            double[] mid = c.clone();
            mid[axis] -= Math.signum(c[axis]) * 0.5;
            for (double[] o : AimPoint.onSide(mid, axis, look, margin)) {
                double turn = AimPoint.off(look, o);
                if (turn >= least) continue;
                if (Math.sqrt(o[0] * o[0] + o[1] * o[1] + o[2] * o[2]) > Config.reach) continue;
                Vec3 at = eye.add(o[0], o[1], o[2]);
                if (!visible(mc, p, b, at)) continue;
                best = at;
                least = turn;
                break;
            }
        }
        return best;
    }
}
