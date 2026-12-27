package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.procgen.themes.BaseThemeGenerator;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** A single dispatch yard. The installation receipt survives all five deployments. */
final class GateHaulerDepot {
    static final String ID = "chief_navigator_gate_hauler_depot";
    static final String INSTALLED = "$chief_navigator_gate_hauler_depot_v1";
    static final String SILENT_GATE = "chief_navigator_deactivated_gate";
    private static final String GATES_PLACED = "$chief_navigator_depot_gates_v1";
    static final int BERTHS = 5;
    private static final float BERTH_DAYS = 180f;
    private static final String SHIP_PREFIX = ID + "_ship_";

    private GateHaulerDepot() {}

    static String shipId(int berth) { return SHIP_PREFIX + berth; }

    static boolean isHauler(SectorEntityToken token) {
        return token != null && token.getId() != null && token.getId().startsWith(SHIP_PREFIX)
                && Entities.DERELICT_GATEHAULER.equals(token.getCustomEntityType());
    }

    static StarSystemAPI choose(List<StarSystemAPI> candidates, Random random) {
        if (candidates.isEmpty()) return null;
        List<StarSystemAPI> mines = new ArrayList<>(), others = new ArrayList<>();
        for (var system : candidates) {
            String past = system.getMemoryWithoutUpdate().getString(SuperiorSalvage.HISTORY);
            (SuperiorHistory.Past.MINING.name().equals(past) ? mines : others).add(system);
        }
        if (mines.isEmpty()) return others.get(random.nextInt(others.size()));
        var mine = mines.get(random.nextInt(mines.size()));
        if (others.isEmpty() || random.nextInt(5) != 0) return mine;
        Vector2f center = mine.getLocation();
        return others.stream().min(Comparator.comparingDouble(other -> Math.hypot(
                center.x - other.getLocation().x, center.y - other.getLocation().y))).orElse(mine);
    }

    // Called only after Superior has been generated, including the first load of older charts.
    static void ensureInstalled(StarSystemAPI expanse) {
        var receipt = expanse.getMemoryWithoutUpdate();
        var sector = Global.getSector();
        if (receipt.contains(INSTALLED)) {
            String id = receipt.getString(INSTALLED);
            for (var system : sector.getStarSystems()) {
                if (id != null && id.equals(system.getOptionalUniqueId()) && system.hasTag(ID)) {
                    placeGates(system);
                    break;
                }
            }
            return;
        }
        List<StarSystemAPI> candidates = new ArrayList<>();
        for (var system : sector.getStarSystems()) {
            if (system.getTags() != null && system.getTags().contains(OrionKnotChartPanelPlugin.WIDER_KNOT)
                    && system.getOptionalUniqueId() != null && system.getCenter() != null
                    && system.getMemoryWithoutUpdate().contains(SuperiorSalvage.HISTORY)) candidates.add(system);
        }
        candidates.sort(Comparator.comparing(StarSystemAPI::getOptionalUniqueId));
        Random random = new Random(0x4841554c4552L ^ String.valueOf(sector.getSeedString()).hashCode());
        var host = choose(candidates, random);
        if (host == null) return;
        // Never infer availability from missing berths. A ship can be out of the sector in transit.
        if (host.getEntityById(ID) == null) install(host, random);
        receipt.set(INSTALLED, host.getOptionalUniqueId());
        placeGates(host);
    }

    private static void install(StarSystemAPI host, Random random) {
        var center = host.getCenter();
        var gaps = BaseThemeGenerator.findGaps(center, 2600f, 18000f, 2400f);
        float radius;
        if (gaps.isEmpty()) {
            radius = Math.max(22000f, center.getRadius() + 3500f);
        } else {
            var gap = gaps.get(random.nextInt(gaps.size()));
            radius = (gap.start + gap.end) * 0.5f;
        }
        var depot = host.addCustomEntity(ID, "Gate Hauler Depot", ID, Factions.NEUTRAL);
        depot.setCircularOrbit(center, random.nextFloat() * 360f, radius, radius / 16f);
        hideUntilFound(depot, 6000f);
        host.addTag(ID);
        SuperiorDescriptions.assign(depot, ID);

        float first = random.nextFloat() * 360f;
        for (int n = 1; n <= BERTHS; n++) {
            var ship = host.addCustomEntity(shipId(n), "Gate Hauler 0" + n,
                    Entities.DERELICT_GATEHAULER, Factions.NEUTRAL);
            float angle = first + (n - 1) * (360f / BERTHS);
            ship.setCircularOrbit(depot, angle, 640f, BERTH_DAYS);
            ship.setFacing(angle);
            hideUntilFound(ship, 4900f);
            var flags = ship.getMemoryWithoutUpdate();
            flags.set("$gateHauler", true);
            flags.set("$explored", true);
            flags.set("$activated", true);
        }
    }

    private static void placeGates(StarSystemAPI host) {
        var depot = host.getEntityById(ID);
        if (depot == null || !ID.equals(depot.getCustomEntityType())
                || depot.getMemoryWithoutUpdate().getBoolean(GATES_PLACED)) return;

        // Match the phase of any remaining Hauler. The rings stay in the yard when it departs.
        float phase = 0f;
        for (int n = 1; n <= BERTHS; n++) {
            var ship = host.getEntityById(shipId(n));
            if (ship != null && ship.getOrbitFocus() == depot) {
                phase = ship.getCircularOrbitAngle();
                break;
            }
        }
        for (int n = 0; n < BERTHS; n++) {
            float angle = phase + n * 360f / BERTHS;
            for (int side : new int[]{-1, 1}) {
                var gate = addGate(host, "berth_" + n + "_" + side);
                gate.setCircularOrbit(depot, angle + side * 10f, 960f, BERTH_DAYS);
            }
        }

        String prefix = host.getOptionalUniqueId() + "_salvage_";
        for (var site : new ArrayList<>(host.getCustomEntities())) {
            if (site.getId() != null && site.getId().startsWith(prefix))
                placePair(host, site, site.getId().substring(prefix.length()));
        }
        int jumpIndex = 0;
        for (var jump : host.getJumpPoints()) {
            if (jump.isAlive()) placePair(host, jump, "jump_" + jumpIndex++);
        }
        depot.getMemoryWithoutUpdate().set(GATES_PLACED, true);
    }

    private static void placePair(StarSystemAPI host, SectorEntityToken site, String key) {
        // Share the site's orbit around its parent so salvaging the site leaves both Gates intact.
        var focus = site.getOrbitFocus();
        float offset = Math.max(260f, site.getRadius() + 145f);
        float radius = site.getCircularOrbitRadius() + offset;
        float spread = (float) Math.toDegrees(Math.asin(150f / radius));
        for (int side : new int[]{-1, 1}) {
            var gate = addGate(host, "site_" + key + "_" + side);
            if (focus != null && site.getCircularOrbitRadius() > 0f && site.getCircularOrbitPeriod() > 0f) {
                gate.setCircularOrbit(focus, site.getCircularOrbitAngle() + side * spread,
                        radius, site.getCircularOrbitPeriod());
            } else {
                gate.setFixedLocation(site.getLocation().x + side * 150f, site.getLocation().y + offset);
            }
        }
    }

    private static SectorEntityToken addGate(StarSystemAPI system, String suffix) {
        String id = SILENT_GATE + "_" + suffix;
        var existing = system.getEntityById(id);
        return existing != null ? existing : system.addCustomEntity(id, "Deactivated Gate", SILENT_GATE, Factions.NEUTRAL);
    }

    private static void hideUntilFound(SectorEntityToken entity, float range) {
        entity.setDiscoverable(true);
        entity.setSensorProfile(1f);
        entity.getDetectedRangeMod().modifyFlat(ID, range);
    }
}
