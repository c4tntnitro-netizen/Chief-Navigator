package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.ids.Planets;
import com.fs.starfarer.api.impl.campaign.ids.Terrain;
import com.fs.starfarer.api.impl.campaign.terrain.BaseRingTerrain.RingParams;
import com.fs.starfarer.api.impl.campaign.terrain.BaseTiledTerrain.TileParams;
import com.fs.starfarer.api.impl.campaign.terrain.NebulaTerrainPlugin;
import java.awt.Color;

/** One-time additions to the existing Pagasae system, including pre-ring saves. */
final class PagasaeTerrain {
    private static final String INSTALLED = "$chief_navigator_pagasae_terrain_v1";
    private static final String PREFIX = "chief_navigator_pagasae_";
    private static final String ATLAS = PREFIX + "nebula";

    private PagasaeTerrain() { }

    static void install(StarSystemAPI system, PlanetAPI pelias) {
        if (system.getMemoryWithoutUpdate().getBoolean(INSTALLED)) return;

        // The yard reaches inward to 711. Cambra's far edge can reach 1690.
        band(system, pelias, "inner", 1, new Color(161, 202, 238, 185), 94f, 410f, 19f);
        band(system, pelias, "main", 3, new Color(232, 244, 255), 166f, 524f, 28f);
        band(system, pelias, "outer", 2, new Color(189, 218, 246, 218), 62f, 651f, 39f);
        // A single gameplay and map region covers all three visual bands.
        if (system.getEntityById(PREFIX + "rings") == null) {
            SectorEntityToken ring = system.addTerrain(Terrain.RING, new RingParams(300f, 522f, pelias));
            ring.setId(PREFIX + "rings");
            ring.setCircularOrbit(pelias, 0f, 0f, 100f);
        }

        moon(system, pelias, "alcestis", "Alcestis", Planets.FROZEN2, 46f, 63f, 1840f, 68f);
        moon(system, pelias, "pisidice", "Pisidice", Planets.FROZEN3, 221f, 82f, 2090f, 82f);
        clouds(system, pelias, PREFIX + "pelias_wisps", 16);
        clouds(system, null, PREFIX + "cloud_banks", 80);
        system.setHasSystemwideNebula(true);
        system.getMemoryWithoutUpdate().set(INSTALLED, true);
    }

    private static void band(StarSystemAPI system, PlanetAPI pelias, String suffix, int index,
                             Color tint, float width, float distance, float period) {
        String id = PREFIX + "ice_" + suffix;
        if (system.getEntityById(id) != null) return;
        system.addRingBand(pelias, "misc", "rings_ice0", 256f, index, tint, width, distance, period)
                .setId(id);
    }

    private static void moon(StarSystemAPI system, PlanetAPI pelias, String suffix, String name,
                             String type, float angle, float radius, float distance, float days) {
        String id = PREFIX + "moon_" + suffix;
        if (system.getEntityById(id) != null) return;
        // addPlanet initializes the circular orbit immediately. setFixedLocation would remove it.
        system.addPlanet(id, pelias, name, type, angle, radius, distance, days);
    }

    private static void clouds(StarSystemAPI system, PlanetAPI focus, String id, int side) {
        if (system.getEntityById(id) != null) return;
        StringBuilder mask = new StringBuilder(side * side);
        for (int row = side - 1; row >= 0; row--) {
            double y = (row + 0.5 - side * 0.5) * NebulaTerrainPlugin.TILE_SIZE;
            for (int col = 0; col < side; col++) {
                double x = (col + 0.5 - side * 0.5) * NebulaTerrainPlugin.TILE_SIZE;
                double r = Math.hypot(x, y);
                double angle = Math.toDegrees(Math.atan2(y, x));
                boolean cloud = focus == null ? systemBank(x, y, r, angle)
                        : r > 2180 && r < 2660 && (Math.abs(angle - 115) < 57 || Math.abs(angle + 60) < 49);
                mask.append(cloud ? 'x' : ' ');
            }
        }
        SectorEntityToken nebula = system.addTerrain(Terrain.NEBULA,
                new TileParams(mask.toString(), side, side, "terrain", ATLAS, 4, 4, null));
        nebula.setId(id);
        if (focus == null) {
            nebula.getLocation().set(0f, 0f);
        } else {
            nebula.setCircularOrbit(focus, 0f, 0f, 100f);
        }
    }

    /** Broken arcs leave the jump routes, relay and Pelias's entire orbit open. */
    private static boolean systemBank(double x, double y, double r, double angle) {
        if (r < 2600 || (r > 4700 && r < 9800)) return false;
        double ripple = 310 * Math.sin(x / 930 + y / 560) + 235 * Math.cos(y / 420 - x / 710)
                + 160 * Math.sin(x / 220 + y / 310);
        double d = r + ripple;
        return bank(d, angle, 127, 28, 3650, 790)
                || bank(d, angle, -103, 39, 3820, 950)
                || bank(d, angle, 39, 34, 12000, 1790)
                || bank(d, angle, -143, 33, 11100, 1370)
                || bank(d, angle, -108, 24, 13600, 940);
    }

    private static boolean bank(double r, double angle, double center, double span,
                                double distance, double width) {
        double t = (angle - center) / span;
        return Math.abs(r - distance - 800 * t) < width * (1 - t*t);
    }
}
