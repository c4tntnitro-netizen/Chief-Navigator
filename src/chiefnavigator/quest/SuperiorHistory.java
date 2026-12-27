package chiefnavigator.quest;

import chiefnavigator.campaign.OrionArm;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.ids.Conditions;
import com.fs.starfarer.api.impl.campaign.ids.Planets;
import com.fs.starfarer.api.impl.campaign.ids.StarTypes;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;

/** The former use of one system within a group. Rank zero is the group's hub. */
record SuperiorHistory(Past past, String hub, int rank) {
    enum Past { MINING, SURVEY, EVACUATION, FUEL, COMMERCIAL, PARADISE, MILITARY,
        PARK, QUARANTINE, PENAL, AGRICULTURE }

    static SuperiorHistory[] assign(String seed, List<StarSystemAPI> systems, List<Vector2f> offsets,
                                    int[] groups, Past[] reserved) {
        var result = new SuperiorHistory[systems.size()];
        for (int i = 0; i < groups.length; i++) {
            if (reserved[i] != null) result[i] = new SuperiorHistory(reserved[i], systems.get(i).getBaseName(), 0);
        }
        Random random = new Random(0x50415354L ^ seed.hashCode());
        // A preserve occupies just one system. Leave another habitable world
        // available for the ruins of the former resort economy.
        if (random.nextInt(8) == 0) {
            int park = -1, suitable = 0;
            double best = 0;
            for (int i = 0; i < groups.length; i++) {
                if (result[i] != null) continue;
                double score = suitability(Past.PARK, systems.get(i), offsets.get(i));
                if (score <= 0) continue;
                suitable++;
                score *= 0.7 + 0.6 * random.nextDouble();
                if (score > best) { best = score; park = i; }
            }
            if (suitable >= 2) result[park] = new SuperiorHistory(Past.PARK, systems.get(park).getBaseName(), 0);
        }
        var members = new LinkedHashMap<Integer, List<Integer>>();
        for (int i = 0; i < groups.length; i++) {
            if (result[i] == null) members.computeIfAbsent(groups[i], unused -> new ArrayList<>()).add(i);
        }
        // Match each history to its best remaining hub, then repeat as needed.
        // Give the more geographically constrained industries first choice.
        var order = new ArrayList<>(List.of(Past.PARADISE, Past.FUEL, Past.MINING, Past.SURVEY,
                Past.COMMERCIAL, Past.MILITARY, Past.EVACUATION));
        while (!members.isEmpty()) {
            for (Past past : order) {
                int hub = -1;
                double best = 0;
                for (var group : members.values()) {
                    for (int i : group) {
                        double score = suitability(past, systems.get(i), offsets.get(i));
                        score *= 0.7 + 0.6 * random.nextDouble();
                        if (score > best) { best = score; hub = i; }
                    }
                }
                if (hub == -1) continue;
                var group = members.remove(groups[hub]);
                assignGroup(result, systems, offsets, past, hub, group);
            }
            Collections.shuffle(order, random);
        }
        return result;
    }

    private static void assignGroup(SuperiorHistory[] result, List<StarSystemAPI> systems,
                                    List<Vector2f> offsets, Past past, int hub, List<Integer> group) {
        Vector2f origin = offsets.get(hub);
        group.sort(Comparator.comparingDouble(i -> Math.hypot(offsets.get(i).x - origin.x,
                offsets.get(i).y - origin.y)));
        for (int r = 0; r < group.size(); r++)
            result[group.get(r)] = new SuperiorHistory(past, systems.get(hub).getBaseName(), r);
    }

    private static double suitability(Past past, StarSystemAPI system, Vector2f p) {
        if (past == Past.COMMERCIAL) return 1 + system.getJumpPoints().size();
        if (past == Past.MILITARY) return 1 + 8 * Math.exp(-OrionArm.distanceToPerseanEdge(p.x, p.y) / 7000);
        if (past == Past.SURVEY) {
            String star = system.getStar() == null ? null : system.getStar().getTypeId();
            boolean compact = StarTypes.BLACK_HOLE.equals(star) || StarTypes.NEUTRON_STAR.equals(star);
            return (compact ? 7 : 2) + 4 * Math.exp(-OrionArm.distanceToPerseanEdge(p.x, p.y) / 7000);
        }
        int best = 0;
        for (var planet : system.getPlanets()) best = Math.max(best, value(past, planet));
        return best;
    }

    /** Use the same resource ranking for the cluster hub and the local station. */
    private static int value(Past past, PlanetAPI planet) {
        if (planet.isStar()) return 0;
        var market = planet.getMarket();
        if (market != null && !market.isPlanetConditionMarketOnly()) return 0;
        if (past == Past.FUEL) {
            if (market != null && (market.hasCondition(Conditions.VOLATILES_PLENTIFUL)
                    || market.hasCondition(Conditions.VOLATILES_ABUNDANT))) return 7;
            if (planet.isGasGiant()) return 4;
            return market != null && market.hasCondition(Conditions.VOLATILES_DIFFUSE) ? 2 : 0;
        }
        if (planet.isGasGiant()) return 0;
        if (past == Past.PARADISE || past == Past.PARK) {
            // Both sets of world descriptions require coasts and open water.
            if (market == null || !market.hasCondition(Conditions.HABITABLE)
                    || !Planets.PLANET_TERRAN.equals(planet.getTypeId())) return 0;
            return market.hasCondition(Conditions.MILD_CLIMATE) ? 10 : 8;
        }
        if (past == Past.MINING) {
            if (market != null && (market.hasCondition(Conditions.ORE_ULTRARICH)
                    || market.hasCondition(Conditions.RARE_ORE_ULTRARICH)
                    || market.hasCondition(Conditions.ORE_RICH)
                    || market.hasCondition(Conditions.RARE_ORE_RICH))) return 7;
            if (market != null && (market.hasCondition(Conditions.ORE_ABUNDANT)
                    || market.hasCondition(Conditions.RARE_ORE_ABUNDANT))) return 4;
            return 1;
        }
        if (past == Past.EVACUATION && market != null) {
            if (market.hasCondition(Conditions.HABITABLE)) return 9;
            if (market.hasCondition(Conditions.ORGANICS_COMMON)
                    || market.hasCondition(Conditions.ORGANICS_ABUNDANT)) return 5;
        }
        return 2;
    }

    PlanetAPI anchor(StarSystemAPI system) {
        if (past == Past.QUARANTINE || past == Past.PENAL || past == Past.AGRICULTURE)
            return (PlanetAPI) system.getEntityById(system.getOptionalUniqueId() + "_focus");
        PlanetAPI anchor = null;
        int best = 0;
        for (PlanetAPI planet : system.getPlanets()) {
            int score = value(past, planet);
            if (score > best) {
                best = score;
                anchor = planet;
            }
        }
        return anchor;
    }
}
