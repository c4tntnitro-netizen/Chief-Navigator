package chiefnavigator.campaign;

import org.lwjgl.util.vector.Vector2f;

/** The two edges of the arm, relative to the saved Knot origin in hyperspace. */
public final class OrionArm {
    private OrionArm() { }

    private static final float DIAGONAL = 0.70710678f;
    public static final float EXTENT = 45000f;
    // The drawn edge falls partway through the original 2200-unit transition.
    private static final float INNER = 700f;
    public static final float OUTER = 1500f;

    // Distance along SW -> NE, then the two transverse limits. The southwest
    // widens toward Orion. The bend by Avici keeps its approaches navigable.
    private static final float[][] SECTIONS = {
        {-45200,  7100,  7100},
        {-42900,   800, 14500},
        {-38200, -5300, 19700},
        {-31800, -9800, 21900},
        {-24600,-12000, 20300},
        {-20000,-12600, 17500},
        {-17400,-12000, 15400},
        {-14300,-10200, 13100},
        {-12100, -9250, 11100},
        {-10700, -7760,  9860},
        { -8000, -8390,  8450},
        { -5000, -8850,  7160},
        { -2500, -9150,  6300},
        {     0, -9310,  5720},
        {  1000, -9200,  5630},
        {  2500, -8330,  5400},
        {  3600, -7550,  4990},
        {  6000, -6900,  4480},
        {  8300, -6130,  4180},
        { 10600, -5280,  4080},
        { 12800, -4350,  4010},
        { 14800, -3300,  3820},
        { 16300, -2110,  3400},
        { 17600,  -600,  2770},
        { 18400,  1350,  1350}
    };

    /** Shortest distance to the northwest (Persean-Orion) edge, not the
     * opposite Sagittarius edge. The diagonal transform preserves lengths. */
    public static double distanceToPerseanEdge(float x, float y) {
        double along = (x + y) * DIAGONAL, across = (y - x) * DIAGONAL;
        double best = Double.POSITIVE_INFINITY;
        for (int i = 1; i < SECTIONS.length; i++) {
            float[] a = SECTIONS[i - 1], b = SECTIONS[i];
            double dx = b[0] - a[0], dy = b[2] - a[2];
            double u = along - a[0], v = across - a[2];
            double t = Math.max(0, Math.min(1, (u * dx + v * dy) / (dx * dx + dy * dy)));
            best = Math.min(best, Math.hypot(u - t * dx, v - t * dy));
        }
        return best;
    }

    /** Signed distance across the arm. Positive positions are inside. */
    public static float clearance(float x, float y) {
        if (Math.abs(x) > EXTENT || Math.abs(y) > EXTENT) return -Float.MAX_VALUE;
        float along = (x + y) * DIAGONAL;
        float across = (y - x) * DIAGONAL;
        float[] start = SECTIONS[0], end = SECTIONS[SECTIONS.length - 1];
        if (along <= start[0] || along >= end[0]) {
            float[] tip = along <= start[0] ? start : end;
            return -(float)Math.hypot(along - tip[0], across - tip[1]);
        }
        int low = 0, high = SECTIONS.length - 1;
        while (high - low > 1) {
            int mid = (low + high) >>> 1;
            if (along < SECTIONS[mid][0]) high = mid;
            else low = mid;
        }
        float[] a = SECTIONS[low], b = SECTIONS[high];
        float t = (along - a[0]) / (b[0] - a[0]);
        float lower = a[1] + t * (b[1] - a[1]);
        float upper = a[2] + t * (b[2] - a[2]);
        return Math.min(across - lower, upper - across);
    }

    public static float abyssFraction(float x, float y) {
        float d = clearance(x, y);
        if (d >= INNER) return 0f;
        if (d <= -OUTER) return 1f;
        float t = (INNER - d) / (INNER + OUTER);
        return t * t * (3f - 2f * t);
    }

    /** Keep staging on the requested bearing, with the navigation buffer applied. */
    public static Vector2f clamp(Vector2f center, Vector2f point, float margin) {
        float dx = point.x - center.x, dy = point.y - center.y;
        if (clearance(dx, dy) >= -margin) return new Vector2f(point);
        float lo = 0f, hi = 1f;
        for (int i = 0; i < 28; i++) {
            float t = (lo + hi) * 0.5f;
            if (clearance(dx * t, dy * t) >= -margin + 1f) lo = t;
            else hi = t;
        }
        return new Vector2f(center.x + dx * lo, center.y + dy * lo);
    }
}
