import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Builds the 4x4 cloud tiles used by native nebula terrain. Run from the mod root. */
public final class BuildPagasaeNebula {
    private static final String PREFIX = "graphics/terrain/chief_navigator_pagasae_nebula";
    // Shadow, body, lit edge and crest sampled from Pagasae's cloud banks.
    private static final int[][] COLORS = {{24,46,64}, {43,67,89}, {105,127,146}, {163,178,192}};
    private static final double[][] FIELD = new double[256][256];

    private static double mix(double a, double b, double f) { return a + (b - a) * f; }
    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }
    private static double smooth(double f) { return f * f * (3 - 2 * f); }

    private static double noise(double x, double y) {
        int i = (int)Math.floor(x), j = (int)Math.floor(y);
        double u = smooth(x-i), v = smooth(y-j);
        double[] a = FIELD[j & 255], b = FIELD[(j+1) & 255];
        return mix(mix(a[i & 255], a[(i+1) & 255], u), mix(b[i & 255], b[(i+1) & 255], u), v);
    }

    private static double cloud(double x, double y) {
        double sum = 0, weight = .55;
        for (int i = 0; i < 6; i++) {
            sum += weight * noise(x, y);
            double u = 1.71*x - 1.12*y;
            y = 1.12*x + 1.71*y;
            x = u;
            weight *= .55;
        }
        return sum;
    }

    private static int pixel(int tile, double u, double v, boolean map) {
        double x = 17.7*tile + 3*u, y = 29.1*tile + 3*v;
        double dx = cloud(x-8, y), dy = cloud(x, y+11);
        double detail = cloud(x + dx*1.5, y + dy*1.5);
        double r = Math.hypot(u + dx*.21, v + dy*.21);
        double density = clamp(1.24 - r*1.42 + .65*detail);
        double feather = smooth(clamp((.97 - Math.hypot(u, v)) * 4));
        double opacity = feather * smooth(density) * (map ? 1.35 : .84);
        double light = clamp(.48 + detail*.55 + (dx-dy)*.27 + .22*(.5-density));
        double tone = 3 * (map ? .73 + .15*light : light);
        int k = Math.min(2, (int)tone);
        int rgb = (int)Math.round(255 * clamp(opacity));
        for (int c = 0; c < 3; c++) {
            rgb = (rgb << 8) | (int)Math.round(mix(COLORS[k][c], COLORS[k+1][c], tone-k));
        }
        return rgb;
    }

    private static void build(int size, boolean map) throws Exception {
        BufferedImage atlas = new BufferedImage(size*4, size*4, BufferedImage.TYPE_INT_ARGB);
        for (int y=0; y<size*4; y++) for (int x=0; x<size*4; x++) {
            atlas.setRGB(x, y, pixel(4*(y/size) + x/size,
                    2*(x%size+.5)/size-1, 2*(y%size+.5)/size-1, map));
        }
        ImageIO.write(atlas, "png", new File(PREFIX + (map ? "_map.png" : ".png")));
    }

    public static void main(String[] args) throws Exception {
        Random random = new Random(0x50454c494153L);
        for (double[] row : FIELD) for (int i=0; i<row.length; i++) row[i] = 2*random.nextDouble()-1;
        build(256, false);
        build(32, true);
    }
}
