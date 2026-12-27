package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.impl.campaign.ids.Planets;
import com.fs.starfarer.api.impl.campaign.ids.StarTypes;
import com.fs.starfarer.api.impl.campaign.procgen.CategoryGenDataSpec;
import com.fs.starfarer.api.impl.campaign.procgen.Constellation;
import com.fs.starfarer.api.impl.campaign.procgen.NameAssigner;
import com.fs.starfarer.api.impl.campaign.procgen.PlanetConditionGenerator;
import com.fs.starfarer.api.impl.campaign.procgen.StarSystemGenerator;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Generate a single system at a fixed point without running sector layout or faction themes. */
final class SuperiorSystemGenerator extends StarSystemGenerator {
    final OrionFrontier.SystemPlan plan;
    private final Random systemRandom;
    private String systemId;
    private boolean gardenPending;

    private SuperiorSystemGenerator(OrionFrontier.SystemPlan plan) {
        super(new CustomConstellationParams(plan.age()));
        this.plan = plan;
        this.systemRandom = random;
        gardenPending = plan.feature() == null &&
                (StarTypes.YELLOW.equals(plan.primary()) || StarTypes.ORANGE.equals(plan.primary()));
        if (plan.type() != null) params.systemTypes.add(plan.type());
        if (plan.primary() != null) params.starTypes.add(plan.primary());
    }

    // Split vanilla generation just before it creates campaign entities. Requeue
    // the picks so generateSystem resumes the same per-system random sequence.
    static SuperiorSystemGenerator prepare(OrionFrontier.SystemPlan plan) {
        Random previous = random;
        try {
            random = new Random(plan.seed());
            var gen = new SuperiorSystemGenerator(plan);
            gen.pickNebulaAndBackground();
            gen.systemType = gen.pickSystemType(plan.age());
            if (gen.systemType == StarSystemType.SINGLE) {
                var spec = gen.pickStar(plan.age());
                if (spec != null) gen.params.starTypes.add(spec.getPlanetType());
            }
            return gen;
        } finally {
            random = previous;
        }
    }

    private record Pair(int host, int companion, double distance) {}

    static List<SuperiorSystemGenerator> consolidate(List<OrionFrontier.SystemPlan> plans) {
        var systems = new ArrayList<SuperiorSystemGenerator>(plans.size());
        for (var plan : plans) systems.add(prepare(plan));
        var pairs = new ArrayList<Pair>();
        for (int i = 0; i < systems.size(); i++) {
            var a = systems.get(i);
            if (!a.single()) continue;
            for (int j = i + 1; j < systems.size(); j++) {
                var b = systems.get(j);
                if (!b.single() || a.plan.group() != b.plan.group()) continue;
                double distance = Math.hypot(a.plan.x() - b.plan.x(), a.plan.y() - b.plan.y());
                // Use the stock inter-system clearance as a center-distance cutoff here.
                if (distance >= MIN_STAR_DIST) continue;
                // A reserved planetary layout needs its own primary. Two such
                // systems cannot share the one inner set of orbits.
                if (a.needsPrimary() && b.needsPrimary()) continue;
                boolean keepB = b.needsPrimary() || (!a.needsPrimary() && b.plan.primary() != null);
                pairs.add(keepB ? new Pair(j, i, distance) : new Pair(i, j, distance));
            }
        }
        // Pair closest first. Keep one original position so consolidation can
        // never move a star into a neighboring group or a saved system.
        pairs.sort(Comparator.comparingDouble(Pair::distance));
        for (Pair pair : pairs) {
            var host = systems.get(pair.host);
            var companion = systems.get(pair.companion);
            if (host == null || companion == null || !host.single() || !companion.single()) continue;
            host.systemType = StarSystemType.BINARY_FAR;
            host.params.starTypes.add(companion.params.starTypes.get(0));
            systems.set(pair.companion, null);
        }
        systems.removeIf(gen -> gen == null);
        return systems;
    }

    private boolean single() {
        return systemType == StarSystemType.SINGLE && params.starTypes.size() == 1;
    }

    private boolean needsPrimary() {
        return gardenPending || plan.feature() != null;
    }

    @Override
    protected void switchPrimaryAndSecondaryIfNeeded(boolean sizeDownSmaller) {
        // Preserve the intended sun and habitable zone for a reserved layout.
        if (!needsPrimary()) super.switchPrimaryAndSecondaryIfNeeded(sizeDownSmaller);
    }

    StarSystemAPI create(String id, Vector2f center) {
        // The vanilla generator and planet condition pickers share a static RNG.
        Random previous = random;
        try {
            random = systemRandom;
            systemId = id;
            params.systemTypes.add(systemType);
            Vector2f location = new Vector2f(center.x + plan.x(), center.y + plan.y());
            generateSystem(location);
            // The native generator removes the failed system if a modded table
            // has no compatible star. Retry that slot with a standard primary.
            if (system == null) {
                params.systemTypes.clear();
                params.starTypes.clear();
                params.systemTypes.add(StarSystemType.SINGLE);
                params.starTypes.add(StarTypes.YELLOW);
                generateSystem(location);
            }
            if (system == null) throw new IllegalStateException("Could not generate " + plan.name());
            finish();
            return system;
        } finally {
            random = previous;
        }
    }

    @Override
    public void pickNebulaAndBackground() {
        nebulaType = random.nextFloat() < constellationAgeData.getProbNebula()
                ? nebulaTypes.get(constellationAge) : NEBULA_NONE;
        var backgrounds = backgroundsByNebulaType.get(nebulaType).clone();
        backgrounds.setRandom(random);
        backgroundName = backgrounds.pick();
    }

    @Override
    protected boolean initSystem(String ignored, Vector2f loc) {
        if (!super.initSystem(plan.name(), loc)) return false;
        system.setOptionalUniqueId(systemId);
        system.setBaseName(plan.name());
        system.setMaxRadiusInHyperspace(750f);
        return true;
    }

    @Override
    public CategoryGenDataSpec pickCategory(GenContext context, String extra, boolean nothingOk) {
        // Reserve a temperate orbit around each of the two planned garden stars.
        // Wide inner belts can skip an orbit index. Use the first orbit across
        // that threshold and let vanilla draw the world, moons and conditions.
        if (gardenPending && context.center == star && context.parent == null && extra == null
                && context.orbitIndex >= starData.getHabZoneStart()) {
            gardenPending = false;
            int index = context.orbitIndex;
            context.orbitIndex = Math.round(starData.getHabZoneStart());
            for (CategoryGenDataSpec cat : Global.getSettings().getAllSpecs(CategoryGenDataSpec.class)) {
                if (CAT_HAB4.equals(cat.getCategory()) && !isCategoryEmpty(cat, context, null, false)) return cat;
            }
            context.orbitIndex = index;
        }
        return super.pickCategory(context, extra, nothingOk);
    }

    @Override
    protected GenResult addPlanetsAndTerrain(float maxOrbitRadius) {
        // Use native habitability, companion, moon and terrain rules. Give even
        // sparse primaries orbits, and raise the upper end by two attempts.
        float min = Math.max(gardenPending ? 5 : 3, starData.getMinOrbits() + starAgeData.getMinExtraOrbits());
        float max = Math.max(min, starData.getMaxOrbits() + starAgeData.getMaxExtraOrbits() + 2);
        float start = centerRadius + STARTING_RADIUS_STAR_BASE + random.nextFloat() * STARTING_RADIUS_STAR_RANGE;
        if (plan.feature() != null) {
            addInnerWorlds();
            start = 9800f; // leave the entire inner group clear of randomly rolled belts and moons
        }
        GenContext context = new GenContext(this, system, systemCenter, starData, null, plan.feature() == null ? 0 : 6,
                starAge.name(), start, maxOrbitRadius, null, -1);
        if (systemType == StarSystemType.BINARY_CLOSE || systemType == StarSystemType.TRINARY_1CLOSE_1FAR)
            context.multipliers.add(COL_BINARY);
        if (systemType == StarSystemType.TRINARY_2CLOSE) context.multipliers.add(COL_TRINARY);
        GenResult result = addOrbitingEntities(context, Math.round(getNormalRandom(min, max)),
                false, true, false, false);
        result.context = context;
        return result;
    }

    private void addInnerWorlds() {
        if (plan.feature() == SuperiorHistory.Past.AGRICULTURE) {
            String[] types = {Planets.PLANET_TERRAN_ECCENTRIC, Planets.PLANET_TERRAN, "jungle"};
            for (int i = 0; i < types.length; i++) {
                float distance = 4100f + 1550f * i + random.nextFloat() * 300f;
                addWorld(i == 0 ? "_focus" : "_farm_" + i, star, types[i], 170f + 45f * random.nextFloat(),
                        random.nextFloat() * 360f, distance, distance / 23f, 3);
            }
            return;
        }
        String type = plan.feature() == SuperiorHistory.Past.QUARANTINE ? Planets.PLANET_TERRAN_ECCENTRIC : Planets.ARID;
        PlanetAPI focus = addWorld("_focus", star, type, 290f, random.nextFloat() * 360f, 5600f, 243f, 3);
        int count = 4 + random.nextInt(3);
        float start = random.nextFloat() * 360f;
        float radius = 1350f + random.nextFloat() * 350f;
        String[] types = {Planets.BARREN, Planets.ROCKY_METALLIC, Planets.ROCKY_ICE, Planets.BARREN2};
        // A common period preserves the gaps as the entire ring orbits its sun.
        for (int i = 0; i < count; i++) {
            addWorld("_ring_" + i, focus, types[random.nextInt(types.length)], 85f + random.nextFloat() * 45f,
                    start + i * 360f / count, radius, radius / 21f, i);
        }
    }

    private PlanetAPI addWorld(String suffix, PlanetAPI focus, String type, float radius, float angle,
                               float distance, float period, int orbit) {
        var planet = system.addPlanet(systemId + suffix, focus, plan.name(), type, angle, radius, distance, period);
        boolean moon = focus != star;
        GenContext context = new GenContext(this, system, star, starData, moon ? focus : null, 0,
                starAge.name(), distance, MAX_ORBIT_RADIUS, moon ? CAT_HAB3 : null, moon ? 3 : -1);
        context.orbitIndex = orbit;
        PlanetConditionGenerator.generateConditionsForPlanet(context, planet);
        allNameableEntitiesAdded.put(planet, List.of(planet));
        return planet;
    }

    private void finish() {
        system.setProcgen(false);
        system.setAge(starAge);
        system.setHasSystemwideNebula(!NEBULA_NONE.equals(nebulaType));
        OdysseyExpanseSystem.applyClusterTags(system);
        system.addTag(OrionKnotChartPanelPlugin.WIDER_KNOT);
        system.generateAnchorIfNeeded();

        // Use the native moon, binary and Lagrange naming tree only for this
        // system. Running assignNames on the shared group would rename old saves.
        Constellation local = new Constellation(Constellation.ConstellationType.NORMAL, starAge);
        local.getSystems().add(system);
        local.setLagrangeParentMap(getLagrangeParentMap());
        local.setAllEntitiesAdded(getAllEntitiesAdded());
        NameAssigner namer = new NameAssigner(local);
        namer.computeNamingTree(system);
        namer.assignStructuralNames(system, plan.name());
        namer.updateJumpPointDestinationNames(system);
        for (var planet : system.getPlanets()) {
            if (planet.getMarket() != null) planet.getMarket().setName(planet.getName());
        }
    }
}
