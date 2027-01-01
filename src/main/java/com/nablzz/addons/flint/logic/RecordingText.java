package com.nablzz.addons.flint.logic;

import com.nablzz.addons.flint.path.Pos;

import java.util.Locale;

/** The lines of a mining recording: a letter for the kind, then comma separated values. */
public final class RecordingText {
    private RecordingText() {}

    public static final int VERSION = 1;
    /** Bits of the keys value. */
    public static final int ATTACK = 1, USE = 2, FORWARD = 4, BACK = 8, LEFT = 16, RIGHT = 32, JUMP = 64, SPRINT = 128,
            SNEAK = 256, ON_GROUND = 512, MACRO = 1024, SCREEN = 2048;

    public static String header(String modVersion, double spread, double fortune, double speed, double reach) {
        return "H," + VERSION + "," + clean(modVersion) + "," + num(spread, 2) + "," + num(fortune, 2) + "," + num(speed, 2) + "," + num(reach, 2);
    }

    /** @param aim the block under the crosshair, or null */
    public static String tick(long ms, double x, double y, double z, double yaw, double pitch, int keys, Pos aim, boolean gravel) {
        return "T," + ms + "," + num(x, 2) + "," + num(y, 2) + "," + num(z, 2) + "," + num(wrap(yaw), 1) + "," + num(wrap(pitch), 1)
                + "," + keys + "," + (aim == null ? ",," : pos(aim)) + "," + (aim != null && gravel ? 1 : 0);
    }

    public static String item(long ms, String id) {
        return "I," + ms + "," + clean(id);
    }

    public static String appeared(long ms, Pos b) {
        return "A," + ms + "," + pos(b);
    }

    public static String broken(long ms, Pos b) {
        return "B," + ms + "," + pos(b);
    }

    public static String end(long ms, int ticks, int gone) {
        return "E," + ms + "," + ticks + "," + gone;
    }

    /** An angle within -180..180. */
    static double wrap(double deg) {
        return deg - 360 * Math.floor((deg + 180) / 360);
    }

    private static String pos(Pos b) {
        return b.x() + "," + b.y() + "," + b.z();
    }

    private static String num(double v, int decimals) {
        String s = String.format(Locale.ROOT, "%." + decimals + "f", v);
        return s.matches("-0\\.0+") ? s.substring(1) : s;
    }

    /** Nothing that would break a line or add a value to it. */
    private static String clean(String s) {
        return s.replaceAll("[,\\s]+", "_");
    }
}
