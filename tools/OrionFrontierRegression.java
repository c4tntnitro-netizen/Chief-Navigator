package chiefnavigator.quest;

import chiefnavigator.campaign.OrionArm;
import com.fs.starfarer.api.impl.campaign.ids.StarTypes;
import com.fs.starfarer.api.impl.campaign.procgen.StarSystemGenerator.StarSystemType;
import org.lwjgl.util.vector.Vector2f;
import java.util.*;

public class OrionFrontierRegression {
    public static void main(String[] args) {
        var original = List.of(new Vector2f(-18000, -11000), new Vector2f(-14000, -11000),
                new Vector2f(-9800, -11000));
        // With a fixed 2500 target, the first pair closes by 1500. The
        // second round moves that pair together toward the remaining star.
        Random fixed = new Random(0) {
            public double nextDouble() { return 650d / 1150; }
        };
        var moved = OrionFrontier.cluster(original, List.of(), fixed);
        if (original.get(0).x != -18000 || moved.get(0).x != -16435
                || moved.get(1).x != -13935 || moved.get(2).x != -11435)
            throw new AssertionError("Hierarchical group translation " + moved);
        var separated = List.of(new Vector2f(-19000, -11000), new Vector2f(-10000, -11000));
        if (!OrionFrontier.cluster(separated, List.of(), fixed).equals(separated))
            throw new AssertionError("Long-distance attraction");
        // Translated cloud with mutually perpendicular directions (2,2,2),
        // (2,-2,0), (1,1,-2). Their squared lengths are 12, 8 and 6.
        double[][] plane = OrionFrontier.principalPlane(new double[][] {
                {12,12,12}, {8,8,8}, {12,8,10}, {8,12,10}, {11,11,8}, {9,9,12}});
        double first = 0, second = 0, cross = 0;
        for (double[] p : plane) {
            first += p[0]*p[0];
            second += p[1]*p[1];
            cross += p[0]*p[1];
        }
        if (!(Math.abs(first - 24) < 1e-8 && Math.abs(second - 16) < 1e-8
                && Math.abs(cross) < 1e-8)) throw new AssertionError("Principal plane");
        int cells = 0;
        for (int x = -45000; x < 0; x += 50)
            for (int y = -45000; y < 0; y += 50)
                if (OrionFrontier.insideFrontier(x, y)) cells++;
        double ratio = cells * 2500.0 / (Math.PI * 7400 * 7400);
        if (ratio < 3 || ratio > 5) throw new AssertionError("Area ratio " + ratio);
        System.out.printf("Usable area %.3fx%n", ratio);
        if (OrionArm.distanceToPerseanEdge(-29000, -6000) >= OrionArm.distanceToPerseanEdge(-13000, -22000))
            throw new AssertionError("Persean edge should be northwest");
        int total = 0, infected = 0;
        double distanceAll = 0, distanceThreat = 0;
        Set<Integer> counts = new HashSet<>();
        List<Vector2f> occupied = List.of(new Vector2f(-12000, -8000));
        for (int i = 0; i < 1000; i++) {
            String seed = "Orion-" + i;
            var systems = OrionFrontier.layout(seed, occupied);
            if (!systems.equals(OrionFrontier.layout(seed, occupied))
                    || systems.equals(OrionFrontier.layout(seed + "a", occupied)))
                throw new AssertionError("Seed " + seed);
            if (systems.size() < 26 || systems.size() > 30)
                throw new AssertionError(seed + " count " + systems.size());
            Set<String> names = new HashSet<>();
            Set<StarSystemType> types = new HashSet<>();
            Set<String> primaries = new HashSet<>();
            Set<SuperiorHistory.Past> special = new HashSet<>();
            var points = new ArrayList<Vector2f>();
            for (var s : systems) {
                if (!names.add(s.name()) || !OrionFrontier.insideFrontier(s.x(), s.y())
                        || Math.hypot(s.x(), s.y()) < 8500
                        || OrionArm.clearance(s.x(), s.y()) < 2000)
                    throw new AssertionError(seed + " position " + s);
                for (var p : occupied)
                    if (Math.hypot(s.x() - p.x, s.y() - p.y) < 3000)
                        throw new AssertionError(seed + " occupied");
                for (var p : points) {
                    double distance = Math.hypot(s.x() - p.x, s.y() - p.y);
                    if (distance < 1650)
                        throw new AssertionError(seed + " spacing");
                }
                points.add(new Vector2f(s.x(), s.y()));
                if (s.age() == null) throw new AssertionError(seed + " missing age");
                if (s.feature() != null && (!special.add(s.feature()) || s.type() != StarSystemType.SINGLE))
                    throw new AssertionError(seed + " special world layout");
                if (systems.get(s.group()).age() != s.age()) throw new AssertionError(seed + " cluster age");
                types.add(s.type());
                primaries.add(s.primary());
                distanceAll += OrionArm.distanceToPerseanEdge(s.x(), s.y());
                total++;
            }
            if (!special.equals(Set.of(SuperiorHistory.Past.AGRICULTURE, SuperiorHistory.Past.QUARANTINE,
                    SuperiorHistory.Past.PENAL))) throw new AssertionError("Missing special system");
            if (!primaries.containsAll(List.of(StarTypes.BLACK_HOLE, StarTypes.NEUTRON_STAR, StarTypes.BLUE_GIANT,
                            StarTypes.YELLOW, StarTypes.ORANGE))
                    || !types.containsAll(List.of(StarSystemType.BINARY_CLOSE, StarSystemType.BINARY_FAR,
                            StarSystemType.TRINARY_1CLOSE_1FAR)) || !types.contains(null))
                throw new AssertionError(seed + " system variety");
            var threats = OrionFrontier.threatSystems(seed, points);
            if (!threats.equals(OrionFrontier.threatSystems(seed, points)) || threats.size() < 3 || threats.size() > 5)
                throw new AssertionError(seed + " Threat selection");
            counts.add(threats.size());
            for (int index : threats) {
                var p = points.get(index);
                distanceThreat += OrionArm.distanceToPerseanEdge(p.x, p.y);
                infected++;
            }
            if (i < 100) checkExtension(seed);
        }
        if (counts.size() != 3 || distanceThreat / infected > distanceAll / total * .85)
            throw new AssertionError("Threat distribution");
        System.out.printf("PASS 1000 seeds, %d systems, %d Threat. Mean edge distance %.0f vs %.0f for all. "
                + "100 save extensions.%n", total, infected, distanceThreat / infected, distanceAll / total);
    }

    private static void checkExtension(String seed) {
        // A twelve-system chart from the original generator.
        var old = List.of(new Vector2f(-16530,-18543), new Vector2f(-25921,-8477),
                new Vector2f(-15385,-11113), new Vector2f(-15169,-14820), new Vector2f(-20284,-20925),
                new Vector2f(-14001,-10196), new Vector2f(-12264,-3781), new Vector2f(-25005,-11083),
                new Vector2f(-14862,-8128), new Vector2f(-19366,-6800), new Vector2f(-15440,-6099),
                new Vector2f(-27437,-11733));
        var names = List.of("Oenopion", "Hyria", "Merope", "Cedalion", "Hyrieus", "Side",
                "Euryale", "Pteleon", "Tanagra", "Chios", "Delos", "Asteria");
        var additions = OrionFrontier.layout(seed, old, names);
        int count = old.size() + additions.size();
        if (count < 26 || count > 30) throw new AssertionError(seed + " migrated count " + count);
        for (var s : additions) {
            if (names.contains(s.name())) throw new AssertionError("Reused name");
            for (var p : old) if (Math.hypot(s.x() - p.x, s.y() - p.y) < 3000)
                throw new AssertionError(seed + " encroached on saved system");
        }
    }
}
