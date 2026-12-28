package chiefnavigator.quest;

import chiefnavigator.campaign.OrionArm;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.ids.StarTypes;
import com.fs.starfarer.api.impl.campaign.procgen.Constellation;
import com.fs.starfarer.api.impl.campaign.procgen.NameGenData;
import com.fs.starfarer.api.impl.campaign.procgen.ProcgenUsedNames.NamePick;
import com.fs.starfarer.api.impl.campaign.procgen.StarAge;
import com.fs.starfarer.api.impl.campaign.procgen.StarSystemGenerator.StarSystemType;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** One campaign-specific constellation southwest of the authored Odyssey systems. */
final class OrionFrontier {
    static final String REGION_NAME = "Orion Knot Sector - Superior";
    private static final String ORIGINAL = "$chief_navigator_orion_frontier_v1";
    private static final String GENERATED = "$chief_navigator_orion_frontier_v2";
    private static final String PREFIX = "chief_navigator_orion_frontier_";

    static boolean isGeneratedSystem(StarSystemAPI system) {
        String id = system.getOptionalUniqueId();
        return id != null && id.startsWith(PREFIX)
                && system.hasTag(OrionKnotChartPanelPlugin.WIDER_KNOT);
    }

    static boolean isReady(StarSystemAPI expanse) {
        return expanse != null && expanse.getMemoryWithoutUpdate().getBoolean(GENERATED);
    }

    private static final List<String> NAMES = List.of(
            "Oenopion", "Hyria", "Merope", "Cedalion", "Hyrieus", "Side",
            "Euryale", "Pteleon", "Tanagra", "Chios", "Delos", "Asteria",
            "Panope", "Elara", "Alcyone", "Sterope", "Cyllene", "Eos",
            "Enope", "Calais", "Aethra", "Pleione", "Erythrae", "Ortygia",
            "Aegina", "Thespiae", "Anthe", "Leto", "Phocis", "Megara",
            "Amalthea", "Taygete", "Callisto", "Icarus", "Alope", "Helike");
    record SystemPlan(String name, int x, int y, int group, StarAge age, StarSystemType type,
                      String primary, SuperiorHistory.Past feature, long seed) {}

    static List<SystemPlan> layout(String seed, List<Vector2f> occupied) {
        return layout(seed, occupied, List.of());
    }

    static List<SystemPlan> layout(String seed, List<Vector2f> occupied, List<String> existingNames) {
        Random random = new Random(0x4f52494f4eL ^ seed.hashCode());
        List<String> names = new ArrayList<>(NAMES);
        Collections.shuffle(names, random);
        names.removeAll(existingNames);
        List<SystemPlan> result = new ArrayList<>();
        // About four times the seven authored systems. Saved stars count toward the total.
        int count = 26 + random.nextInt(5) - existingNames.size();
        if (count <= 0) return result;
        List<Vector2f> projected = projectedPositions(random, count, occupied, !existingNames.isEmpty());
        // Age follows the final association, with native overrides for individual
        // stars. Reserve a few unusual systems, then use vanilla's weighted draws.
        int[] association = new int[projected.size()];
        List<Vector2f> positions = cluster(projected, occupied,
                new Random(0x47524f5550L ^ seed.hashCode()), association);
        Random contents = new Random(0x5354415253L ^ seed.hashCode());
        StarAge[] ages = new StarAge[positions.size()];
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < positions.size(); i++) order.add(i);
        Collections.shuffle(order, contents);
        for (int i = 0; i < positions.size(); i++) {
            Vector2f point = positions.get(i);
            int group = association[i];
            if (ages[group] == null) ages[group] = switch (contents.nextInt(3)) {
                case 0 -> StarAge.YOUNG;
                case 1 -> StarAge.AVERAGE;
                default -> StarAge.OLD;
            };
            int pick = order.get(i);
            StarSystemType type = switch (pick) {
                case 0, 1, 2, 6, 7, 8, 9, 10 -> StarSystemType.SINGLE;
                case 3 -> StarSystemType.BINARY_CLOSE;
                case 4 -> StarSystemType.BINARY_FAR;
                case 5 -> StarSystemType.TRINARY_1CLOSE_1FAR;
                default -> null; // Let the installed system tables choose.
            };
            String primary = switch (pick) {
                case 0 -> StarTypes.BLACK_HOLE;
                case 1 -> StarTypes.NEUTRON_STAR;
                case 2 -> StarTypes.BLUE_GIANT;
                case 6, 8, 10 -> StarTypes.YELLOW;
                case 7, 9 -> StarTypes.ORANGE;
                default -> null;
            };
            SuperiorHistory.Past feature = switch (pick) {
                case 8 -> SuperiorHistory.Past.QUARANTINE;
                case 9 -> SuperiorHistory.Past.PENAL;
                case 10 -> SuperiorHistory.Past.AGRICULTURE;
                default -> null;
            };
            result.add(new SystemPlan(names.get(i), (int) point.x, (int) point.y,
                    group, ages[group], type, primary, feature, contents.nextLong()));
        }
        return result;
    }

    // Fit each projection as a whole. Changing the aspect ratio or pushing
    // individual stars apart would distort the geometry selected by PCA.
    private static List<Vector2f> projectedPositions(Random random, int count, List<Vector2f> occupied,
                                                     boolean extending) {
        List<Vector2f> best = List.of();
        // Include spare candidates in the same projection when existing stars
        // take up part of the footprint. Keep the first valid points in draw order.
        double[][] cloud = new double[extending ? count * 2 : count][3];
        boolean[] keep = new boolean[cloud.length];
        for (int attempt = 0; attempt < 128; attempt++) {
            if (attempt == 32) {
                cloud = new double[count * 3][3];
                keep = new boolean[cloud.length];
            }
            // Resample rejected stars in 3D, then recompute the plane for the
            // entire cloud. Restart periodically to escape a poor fit.
            for (int n = 0; n < cloud.length; n++) {
                if (attempt % 32 != 0 && keep[n]) continue;
                double[] p = cloud[n];
                // Rejection sampling gives uniform density within the unit ball.
                do {
                    for (int k = 0; k < 3; k++) p[k] = random.nextDouble() * 2 - 1;
                } while (p[0]*p[0] + p[1]*p[1] + p[2]*p[2] > 1);
            }
            double[][] plane = principalPlane(cloud);
            int mostPlaced = -1;
            for (int trial = 0; trial < 16; trial++) {
                double angle = random.nextDouble() * Math.PI * 2;
                double scale = 14500 + random.nextDouble() * 4600;
                double c = scale * Math.cos(angle), s = scale * Math.sin(angle);
                // Bias additions to an older chart toward the newly opened southwest.
                int cx = (extending ? -29200 : -24100) + random.nextInt(5400);
                int cy = (extending ? -21800 : -18000) + random.nextInt(5400);
                List<Vector2f> positions = new ArrayList<>(count);
                boolean[] accepted = new boolean[cloud.length];
                for (int n = 0; n < cloud.length; n++) {
                    double[] p = plane[n];
                    int x = cx + (int) Math.round(c*p[0] - s*p[1]);
                    int y = cy + (int) Math.round(s*p[0] + c*p[1]);
                    if (!insideFrontier(x, y)) continue;
                    if (near(occupied, x, y, 3000) || near(positions, x, y, MIN_SPACING)) continue;
                    accepted[n] = true;
                    positions.add(new Vector2f(x, y));
                    if (positions.size() == count) return positions;
                }
                if (positions.size() > mostPlaced) {
                    mostPlaced = positions.size();
                    keep = accepted;
                }
                if (positions.size() > best.size()) best = positions;
            }
        }
        // A heavily occupied arm may only have room for part of a cloud.
        return best;
    }

    private static final int MIN_SPACING = 1650;

    private record Link(int left, int right, double distance, double dx, double dy) {}

    /** Join nearby groups using their closest pair of stars. Within a round each
     * group participates once, and all translations use the same snapshot. */
    static List<Vector2f> cluster(List<Vector2f> points, List<Vector2f> occupied, Random random) {
        return cluster(points, occupied, random, new int[points.size()]);
    }

    private static List<Vector2f> cluster(List<Vector2f> points, List<Vector2f> occupied,
                                          Random random, int[] association) {
        List<List<Integer>> groups = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) groups.add(List.of(i));
        for (int round = 0; round < 3; round++) {
            List<Link> links = new ArrayList<>();
            for (int i = 0; i < groups.size(); i++) {
                for (int j = 0; j < i; j++) {
                    if (groups.get(i).size() + groups.get(j).size() > 5) continue;
                    Link closest = null;
                    for (int a : groups.get(i)) {
                        for (int b : groups.get(j)) {
                            double dx = points.get(b).x - points.get(a).x;
                            double dy = points.get(b).y - points.get(a).y;
                            double d = Math.hypot(dx, dy);
                            if (d < 8000 && (closest == null || d < closest.distance))
                                closest = new Link(i, j, d, dx, dy);
                        }
                    }
                    if (closest != null) links.add(closest);
                }
            }
            if (links.isEmpty()) break;
            links.sort(java.util.Comparator.comparingDouble(Link::distance));
            boolean[] used = new boolean[groups.size()];
            List<List<Integer>> next = new ArrayList<>();
            Vector2f[] steps = new Vector2f[points.size()];
            for (Link link : links) {
                if (used[link.left] || used[link.right]) continue;
                used[link.left] = used[link.right] = true;
                List<Integer> left = groups.get(link.left), right = groups.get(link.right);
                List<Integer> merged = new ArrayList<>(left);
                merged.addAll(right);
                next.add(merged);
                // Smaller groups travel farther. Preserve each group's internal shape.
                double target = 1850 + random.nextDouble() * 1150;
                double fraction = Math.max(0, 1 - target / link.distance) / (5 * merged.size());
                for (int id : merged) {
                    double weight = left.contains(id) ? right.size() : -left.size();
                    steps[id] = new Vector2f((float) Math.rint(link.dx * fraction * weight),
                            (float) Math.rint(link.dy * fraction * weight));
                }
            }
            for (int i = 0; i < groups.size(); i++) if (!used[i]) next.add(groups.get(i));
            groups = next;

            // Accept each substep atomically so a blocked star cannot split a group.
            for (int step = 0; step < 5; step++) {
                List<Vector2f> moved = new ArrayList<>(points.size());
                for (int i = 0; i < points.size(); i++) {
                    Vector2f p = points.get(i);
                    if (steps[i] != null) p = Vector2f.add(p, steps[i], null);
                    int x = (int) p.x, y = (int) p.y;
                    if (!insideFrontier(x, y) || near(occupied, x, y, 3000)
                            || near(moved, x, y, MIN_SPACING)) break;
                    moved.add(p);
                }
                if (moved.size() != points.size()) break;
                points = moved;
            }
        }
        for (List<Integer> group : groups)
            for (int member : group) association[member] = group.get(0);
        return points;
    }

    static boolean insideFrontier(int x, int y) {
        return x >= -38900 && x <= -3500 && y >= -29200 && y <= -1500
                && Math.hypot(x, y) >= 8500 && OrionArm.clearance(x, y) >= 2000;
    }

    private static boolean near(List<Vector2f> stars, int x, int y, float radius) {
        for (Vector2f star : stars) {
            float dx = x - star.x, dy = y - star.y;
            if (dx*dx + dy*dy < radius*radius) return true;
        }
        return false;
    }

    /** One-sided Jacobi SVD. Orthogonalize the centered coordinate columns
     * by rotating the cloud, then retain the two highest-variance axes. */
    static double[][] principalPlane(double[][] cloud) {
        double[] mean = new double[3];
        for (double[] p : cloud)
            for (int i = 0; i < 3; i++) mean[i] += p[i] / cloud.length;
        double[][] data = new double[cloud.length][3];
        for (int n = 0; n < cloud.length; n++)
            for (int i = 0; i < 3; i++) data[n][i] = cloud[n][i] - mean[i];

        for (int sweep = 0; sweep < 12; sweep++) {
            boolean converged = true;
            for (int i = 0; i < 2; i++) {
                for (int j = i + 1; j < 3; j++) {
                    double a = 0, b = 0, cross = 0;
                    for (double[] p : data) {
                        a += p[i]*p[i];
                        b += p[j]*p[j];
                        cross += p[i]*p[j];
                    }
                    if (Math.abs(cross) <= 1e-12 * (a + b)) continue;
                    converged = false;
                    double angle = 0.5 * Math.atan2(2 * cross, a - b);
                    double c = Math.cos(angle), s = Math.sin(angle);
                    for (double[] p : data) {
                        double u = p[i], v = p[j];
                        p[i] = c*u + s*v;
                        p[j] = c*v - s*u;
                    }
                }
            }
            if (converged) break;
        }
        double[] variance = new double[3];
        for (double[] p : data)
            for (int i = 0; i < 3; i++) variance[i] += p[i]*p[i];
        List<Integer> axes = new ArrayList<>(List.of(0, 1, 2));
        axes.sort((i, j) -> Double.compare(variance[j], variance[i]));
        double[][] plane = new double[data.length][2];
        for (int n = 0; n < data.length; n++) {
            plane[n][0] = data[n][axes.get(0)];
            plane[n][1] = data[n][axes.get(1)];
        }
        return plane;
    }

    /** Weighted sampling without replacement. Halve the weight per 4500 units inland. */
    static Set<Integer> threatSystems(String seed, List<Vector2f> offsets) {
        Random random = new Random(0x544852454154L ^ seed.hashCode());
        int count = Math.min(offsets.size(), 3 + random.nextInt(3));
        double[] priority = new double[offsets.size()];
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < offsets.size(); i++) {
            Vector2f p = offsets.get(i);
            double weight = Math.pow(0.5, OrionArm.distanceToPerseanEdge(p.x, p.y) / 4500);
            priority[i] = -Math.log(1 - random.nextDouble()) / weight;
            order.add(i);
        }
        order.sort(java.util.Comparator.comparingDouble(i -> priority[i]));
        return new HashSet<>(order.subList(0, count));
    }

    // The native map calls NameAssigner.isNameSpecial even for dimmed, unselectable stars.
    // A display override alone leaves its NamePick null. Never rerun system naming on a save.
    private static void ensureMapName(Constellation group) {
        if (group == null || group.getNamePick() != null) return;
        group.setNamePick(new NamePick(new NameGenData(REGION_NAME, null), REGION_NAME, null));
    }

    static void ensureGenerated(StarSystemAPI expanse) {
        SectorAPI sector = Global.getSector();
        if (expanse == null || !sector.getMemoryWithoutUpdate().getBoolean(MenelausTrial.FINAL_DEBRIEF_COMPLETE)) return;
        if (isReady(expanse)) {
            for (var system : sector.getStarSystems()) {
                if (isGeneratedSystem(system)) ensureMapName(system.getConstellation());
            }
            GateHaulerDepot.ensureInstalled(expanse);
            return;
        }
        boolean extending = expanse.getMemoryWithoutUpdate().getBoolean(ORIGINAL);
        Vector2f center = OdysseyExpanseSystem.getOdysseyHoleCenter();
        List<Vector2f> occupied = new ArrayList<>();
        List<String> existingNames = new ArrayList<>();
        Constellation group = null;
        Set<String> ids = new HashSet<>();
        List<StarSystemAPI> systems = new ArrayList<>();
        for (StarSystemAPI other : sector.getStarSystems()) {
            String id = other.getOptionalUniqueId();
            Vector2f offset = Vector2f.sub(other.getLocation(), center, null);
            // Distant systems cannot intersect the placement area or its 3000-unit buffer.
            if (Math.abs(offset.x) <= OrionArm.EXTENT && Math.abs(offset.y) <= OrionArm.EXTENT)
                occupied.add(offset);
            if (id == null || !id.startsWith(PREFIX)) continue;
            if (!extending || !other.getTags().contains(OrionKnotChartPanelPlugin.WIDER_KNOT)
                    || other.getConstellation() == null || !ids.add(id)) return;
            if (group == null) group = other.getConstellation();
            if (group != other.getConstellation()) return;
            existingNames.add(other.getBaseName());
            systems.add(other);
        }
        // Only append to an intact original constellation. Never renumber or move saved systems.
        if (extending && group == null) return;
        for (int i = 0; i < ids.size(); i++) if (!ids.contains(PREFIX + i)) return;
        String seed = String.valueOf(sector.getSeedString());
        systems.sort(java.util.Comparator.comparingInt(s ->
                Integer.parseInt(s.getOptionalUniqueId().substring(PREFIX.length()))));
        // Consolidate only this new batch. Assign IDs, histories, salvage and
        // Threat patrols to the final maps, never to an absorbed companion.
        var plans = SuperiorSystemGenerator.consolidate(layout(seed, occupied, existingNames));
        int saved = systems.size();
        int[] groups = new int[saved + plans.size()];
        SuperiorHistory.Past[] reserved = new SuperiorHistory.Past[groups.length];
        if (saved > 0) {
            // Test charts predate saved group membership. Reconstruct their
            // associations on a copy and discard all proposed translations.
            List<Vector2f> prior = new ArrayList<>();
            for (StarSystemAPI system : systems)
                prior.add(Vector2f.sub(system.getLocation(), center, null));
            cluster(prior, List.of(), new Random(0x47524f5550L ^ seed.hashCode()), groups);
        }
        if (group == null) group = new Constellation(Constellation.ConstellationType.NORMAL, StarAge.OLD);
        group.setNameOverride(REGION_NAME);
        ensureMapName(group);
        for (int i = 0; i < plans.size(); i++) {
            SystemPlan plan = plans.get(i).plan;
            groups[saved + i] = saved + plan.group();
            reserved[saved + i] = plan.feature();
            String id = PREFIX + (saved + i);
            StarSystemAPI system = plans.get(i).create(id, center);
            system.setConstellation(group);
            group.getSystems().add(system);
            systems.add(system);
        }
        List<Vector2f> offsets = new ArrayList<>();
        for (StarSystemAPI system : systems)
            offsets.add(Vector2f.sub(system.getLocation(), center, null));
        Set<Integer> threats = threatSystems(seed, offsets);
        var histories = SuperiorHistory.assign(seed, systems, offsets, groups, reserved);
        SuperiorSalvage salvage = new SuperiorSalvage(seed);
        for (int i = 0; i < systems.size(); i++) {
            StarSystemAPI system = systems.get(i);
            long localSeed = (seed + "/" + system.getOptionalUniqueId()).hashCode();
            // Existing test worlds keep their orbits and survey history.
            salvage.populate(system, histories[i], new Random(localSeed), i < saved);
            if (threats.contains(i)) {
                system.getMemoryWithoutUpdate().set("$chief_navigator_superior_threat", true);
                OrionSeededPatrols.ensureInstalled(system, "superior_starving_" + i,
                        OrionSeededPatrols.Kind.STARVING, 3 + new Random(0x504154524f4cL ^ localSeed).nextInt(3),
                        "hunting through " + system.getBaseName(), 6f, 14f);
            }
        }
        expanse.getMemoryWithoutUpdate().set(GENERATED, true);
        GateHaulerDepot.ensureInstalled(expanse);
    }
}
