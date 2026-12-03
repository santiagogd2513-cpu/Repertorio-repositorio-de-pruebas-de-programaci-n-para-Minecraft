package modbase.impact;

final class CraterShape {
    static final int RADIUS = 54;
    static final int RIM = 57;
    private static final int CORE = 7;

    private CraterShape() {}

    // A flat core reaches the minimum build height. The sloped bowl and irregular
    // rim are based on the impact point rather than a global world elevation.
    static int floor(int x, int z, int centerY, int minimum) {
        double radius = Math.hypot(x, z);
        double angle = Math.atan2(z, x);
        double edge = RADIUS + 2 * Math.sin(angle * 5) + Math.sin(angle * 11);
        if (radius >= edge) {
            return Integer.MAX_VALUE;
        }
        if (radius <= CORE) {
            return minimum;
        }
        double fraction = (radius - CORE) / (edge - CORE);
        double depth = Math.pow(Math.max(0, 1 - fraction * fraction), 1.65);
        return centerY - (int) Math.round((centerY - minimum) * depth);
    }
}
