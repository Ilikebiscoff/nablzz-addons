package com.nablzz.addons.flint.logic;

/** Where on the side of a block to look so that the camera has to turn the least. */
public final class AimPoint {
    private AimPoint() {}

    /**
     * The places on a side of a 1x1x1 block, the best one first, then others for when that one is hidden.
     *
     * @param mid    middle of the side, seen from the eye
     * @param axis   0, 1 or 2: the side looks along x, y or z
     * @param look   view direction
     * @param margin how far the best one stays away from the edges, 0 to 0.5
     */
    public static double[][] onSide(double[] mid, int axis, double[] look, double margin) {
        double r = 0.5 - margin;
        int a = axis == 0 ? 1 : 0, b = axis == 2 ? 1 : 2;
        double[][] out = new double[10][];
        out[0] = nearest(mid, axis, a, b, look, r);
        int n = 1;
        for (int i = -1; i <= 1; i++)
            for (int j = -1; j <= 1; j++) out[n++] = at(mid, a, b, i * 0.28, j * 0.28);
        java.util.Arrays.sort(out, 1, out.length, java.util.Comparator.comparingDouble(q -> off(look, q)));
        return out;
    }

    private static double[] nearest(double[] mid, int axis, int a, int b, double[] look, double r) {
        // where the crosshair meets the plane of the side, pulled onto the side; then refined, as the nearest
        // place in the plane is not always the smallest turn
        double t = look[axis] == 0 ? -1 : mid[axis] / look[axis];
        double u = t <= 0 ? 0 : Math.clamp(look[a] * t - mid[a], -r, r), v = t <= 0 ? 0 : Math.clamp(look[b] * t - mid[b], -r, r);
        for (double step = r; step > 0.02; step /= 2)
            for (boolean better = true; better; ) {
                better = false;
                double now = off(look, at(mid, a, b, u, v));
                for (int k = 0; k < 4; k++) {
                    double u2 = Math.clamp(u + (k == 0 ? step : k == 1 ? -step : 0), -r, r), v2 = Math.clamp(v + (k == 2 ? step : k == 3 ? -step : 0), -r, r);
                    double then = off(look, at(mid, a, b, u2, v2));
                    if (then >= now - 1e-9) continue;
                    u = u2;
                    v = v2;
                    now = then;
                    better = true;
                }
            }
        return at(mid, a, b, u, v);
    }

    private static double[] at(double[] mid, int a, int b, double u, double v) {
        double[] p = mid.clone();
        p[a] += u;
        p[b] += v;
        return p;
    }

    /** Degrees between the crosshair and a place. */
    public static double off(double[] look, double[] p) {
        return TargetScore.angle(look[0], look[1], look[2], p[0], p[1], p[2]);
    }
}
