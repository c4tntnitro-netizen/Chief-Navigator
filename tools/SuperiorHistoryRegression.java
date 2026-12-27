package chiefnavigator.quest;

import chiefnavigator.quest.SuperiorHistory.Past;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.MarketConditionAPI;
import com.fs.starfarer.campaign.rules.Memory;
import com.fs.starfarer.api.impl.campaign.ids.*;
import com.fs.starfarer.api.impl.campaign.procgen.*;
import com.fs.starfarer.api.impl.campaign.procgen.StarSystemGenerator.StarSystemType;
import org.json.*;
import org.lwjgl.util.vector.Vector2f;

import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;

import static chiefnavigator.quest.OrionKnotChartRegression.mock;
import static chiefnavigator.quest.OrionKnotChartRegression.check;

/** Run the installed generator up to initStar, then exercise histories with fixture planets. */
public class SuperiorHistoryRegression {
    private static final Map<Class<?>, Map<String, Object>> specs = new HashMap<>();
    private static final List<PlanetSpecAPI> stars = new ArrayList<>();
    private static final Set<String> descriptions = new HashSet<>();
    private static final Set<String> variants = new HashSet<>();
    private static final String CORE = "../../starsector-core/data/";
    private static final RuntimeException starPicked = new RuntimeException();
    private static final RuntimeException outerOrbits = new RuntimeException();
    private static final RuntimeException orbitsNeeded = new RuntimeException();
    private static String primary, background;
    private static final Vector2f position = new Vector2f();

    static JSONArray csv(String path) throws Exception {
        Method parser;
        try {
            parser = Class.forName("com.fs.starfarer.loading.G").getMethod("o00000", String.class);
        } catch (ClassNotFoundException | NoSuchMethodException ex) {
            parser = Class.forName("com.fs.starfarer.loading.void").getMethod("super", String.class);
        }
        return (JSONArray) parser.invoke(null, Files.readString(Path.of(path)));
    }

    static void load() throws Exception {
        for (String table : List.of("age", "location", "star")) {
            JSONArray rows = csv(CORE + "campaign/procgen/" + table + "_gen_data.csv");
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String id = row.optString("id");
                if (id.isBlank() || id.startsWith("#")) continue;
                Object spec = switch (table) {
                    case "age" -> new AgeGenDataSpec(row);
                    case "location" -> new LocationGenDataSpec(row);
                    default -> new StarGenDataSpec(row);
                };
                specs.computeIfAbsent(spec.getClass(), key -> new HashMap<>()).put(id, spec);
                if (table.equals("star")) stars.add(mock(PlanetSpecAPI.class, (m,a) -> switch (m) {
                    case "getPlanetType" -> id;
                    case "isStar" -> true;
                    default -> null;
                }));
            }
        }
        JSONArray rows = csv("data/strings/descriptions.csv");
        Set<String> continuations = new HashSet<>();
        for (int i = 0; i < rows.length(); i++) {
            var row = rows.getJSONObject(i);
            String id = row.optString("id");
            if (!id.startsWith("chief_navigator_superior_")) continue;
            check(descriptions.add(id) && "CUSTOM".equals(row.getString("type")), id);
            String[] paragraphs = row.getString("text1").replace("\r\n", "\n").split("\n\n", -1);
            check(paragraphs.length == 2 && !paragraphs[0].isBlank() && !paragraphs[1].isBlank(),
                    "Expected two paragraphs in text1 for " + id);
            check(continuations.add(paragraphs[1].strip()), "Repeated second paragraph in " + id);
        }
        try (var files = Files.walk(Path.of(CORE + "variants"))) {
            files.filter(Files::isRegularFile).forEach(f -> variants.add(f.getFileName().toString()));
        }
    }

    static void pick(OrionFrontier.SystemPlan plan) {
        primary = background = null;
        var random = StarSystemGenerator.random;
        try {
            SuperiorSystemGenerator.prepare(plan).create("test", new Vector2f(17000, 30000));
            throw new AssertionError("Missed primary");
        } catch (RuntimeException e) {
            if (e != starPicked) throw e;
        }
        check(random == StarSystemGenerator.random, "Restore global RNG");
        check(position.x == 17000 + plan.x() && position.y == 30000 + plan.y(), "Star coordinates");
        check(primary != null && (plan.primary() == null || plan.primary().equals(primary)), "Star draw");
        check(background != null && Files.exists(Path.of("../../starsector-core", background)), "Background");
    }

    private static PlanetAPI world(String type, String... conditions) {
        var market = mock(MarketAPI.class, (m, a) -> switch (m) {
            case "isPlanetConditionMarketOnly" -> true;
            case "hasCondition" -> List.of(conditions).contains(a[0]);
            default -> null;
        });
        return mock(PlanetAPI.class, (m, a) -> switch (m) {
            case "getMarket" -> market;
            case "getTypeId" -> type;
            case "isGasGiant" -> type.equals("gas_giant");
            default -> null;
        });
    }

    static final class Body {
        final Set<String> conditions = new HashSet<>(List.of(Conditions.MILD_CLIMATE,
                Conditions.FARMLAND_POOR, Conditions.LOW_GRAVITY));
        final Memory memory = new Memory();
        final Object[] orbit;
        final PlanetAPI planet;
        String desc;
        Body(Object[] args) {
            orbit = args;
            var condition = mock(MarketConditionAPI.class, (m,a) -> null);
            var market = mock(MarketAPI.class, (m,a) -> switch (m) {
                case "isPlanetConditionMarketOnly" -> true;
                case "getSpecificCondition" -> condition;
                case "hasCondition" -> conditions.contains(a[0]);
                case "removeCondition" -> { conditions.remove(a[0]); yield null; }
                case "addCondition" -> { conditions.add((String)a[0]); yield a[0]; }
                default -> null;
            });
            planet = mock(PlanetAPI.class, (m,a) -> switch (m) {
                case "getMemoryWithoutUpdate" -> memory;
                case "getMarket" -> market;
                case "getCustomDescriptionId" -> desc;
                case "setCustomDescriptionId" -> desc = (String)a[0];
                case "getContainingLocation" -> throw orbitsNeeded;
                case "getId" -> args[0];
                case "getTypeId" -> args[3];
                default -> null;
            });
        }
    }

    static void innerWorlds(OrionFrontier.SystemPlan plan) {
        SectorAPI original = Global.getSector();
        Map<String,Body> bodies = new LinkedHashMap<>();
        var starSpec = stars.stream().filter(s -> s.getPlanetType().equals(plan.primary())).findFirst().orElseThrow();
        var star = mock(PlanetAPI.class,(m,a) -> switch (m) {
            case "getSpec" -> starSpec;
            case "getLocation" -> new Vector2f();
            case "getRadius" -> 800f;
            case "getTypeId" -> plan.primary();
            case "isStar" -> true;
            default -> null;
        });
        Memory memory = new Memory();
        var system = mock(StarSystemAPI.class,(m,a) -> switch (m) {
            case "getLocation" -> new Vector2f();
            case "getMemoryWithoutUpdate" -> memory;
            case "getOptionalUniqueId" -> "test";
            case "initStar","getStar" -> star;
            case "addPlanet" -> {
                var body = new Body(a);
                check(bodies.put((String)a[0], body) == null,"Duplicated planet");
                yield body.planet;
            }
            case "getEntityById" -> bodies.get(a[0]).planet;
            default -> null;
        });
        try {
            Global.setSector(mock(SectorAPI.class, (m,a) -> m.equals("createStarSystem") ? system : null));
            try {
                SuperiorSystemGenerator.prepare(plan).create("test", new Vector2f());
                throw new AssertionError("Missed outer orbits");
            } catch (RuntimeException e) { if (e != outerOrbits) throw e; }
            var h = new SuperiorHistory(plan.feature(), plan.name(), 0);
            try {
                new SuperiorSalvage("fixture").populate(system, h, new Random(plan.seed()), false);
                throw new AssertionError("Missed station anchor");
            } catch (RuntimeException e) { if (e != orbitsNeeded) throw e; }
            var focus = bodies.get("test_focus");
            if (plan.feature() == Past.AGRICULTURE) {
                check(bodies.size() == 3, "Agricultural count");
                Set<String> hazards = new HashSet<>();
                for (var b : bodies.values()) {
                    check(b.orbit[1] == star && Collections.disjoint(b.conditions,
                            List.of(Conditions.LOW_GRAVITY, Conditions.MILD_CLIMATE, Conditions.FARMLAND_POOR)), "Farm conflicts");
                    check(b.conditions.contains(Conditions.FARMLAND_RICH) ^ b.conditions.contains(Conditions.FARMLAND_BOUNTIFUL), "Farm quality");
                    for (var hazard : List.of(Conditions.HIGH_GRAVITY, Conditions.EXTREME_WEATHER, Conditions.INIMICAL_BIOSPHERE))
                        if (b.conditions.contains(hazard))
                            check(b.desc.contains(hazard) && hazards.add(hazard), "Farm text " + b.desc);
                }
                check(hazards.size() == 3,"Farm hazards");
            } else {
                check(focus.desc.contains(plan.feature().name().toLowerCase(Locale.ROOT) + "_world_"),"Focus text");
                int n = bodies.size() - 1;
                check(n >= 4 && n <= 6, "Ring count");
                var first = bodies.get("test_ring_0").orbit;
                for (int i = 0; i < n; i++) {
                    var b = bodies.get("test_ring_" + i);
                    check(b.orbit[1] == focus.planet && b.desc == null && first[6].equals(b.orbit[6])
                            && first[7].equals(b.orbit[7]), "Co-orbital satellites");
                    check(Math.abs((float)b.orbit[4] - (float)first[4] - i * 360f / n) < .01f, "Angular gap");
                }
            }
        } finally {
            Global.setSector(original);
        }
    }

    private static OrionFrontier.SystemPlan candidate(String name, int x, int group, StarSystemType type,
                                                       String star, Past feature) {
        return new OrionFrontier.SystemPlan(name, x, -12000, group, StarAge.AVERAGE, type, star, feature, x);
    }

    private static PlanetAPI sun(String type, float radius) {
        PlanetSpecAPI spec = stars.stream().filter(s -> type.equals(s.getPlanetType())).findFirst().orElseThrow();
        return mock(PlanetAPI.class, (m,a) -> switch (m) {
            case "getSpec" -> spec;
            case "getTypeId" -> type;
            case "getRadius" -> radius;
            case "getLocation" -> new Vector2f();
            case "isStar" -> true;
            default -> null;
        });
    }

    private static void checkConsolidation() {
        var single = StarSystemType.SINGLE;
        var a = candidate("A", -18000, 0, single, StarTypes.RED_DWARF, null);
        var b = candidate("B", -16100, 0, single, StarTypes.YELLOW, null);
        var c = candidate("C", -14400, 0, single, StarTypes.BLUE_GIANT, null);
        var rng = StarSystemGenerator.random;
        var maps = SuperiorSystemGenerator.consolidate(List.of(a, b, c));
        check(maps.size() == 2 && maps.get(0).plan == a && maps.get(1).plan == b,
                "Nearest pair first, keep garden host, no transitive chain");
        for (var other : List.of(
                candidate("Edge", -18100, 0, single, StarTypes.WHITE_DWARF, null),
                candidate("Foreign", -18000, 1, single, StarTypes.RED_DWARF, null),
                candidate("Binary", -18000, 0, StarSystemType.BINARY_CLOSE, null, null),
                candidate("Cloud", -18000, 0, StarSystemType.NEBULA, null, null),
                candidate("Farm", -18000, 0, single, StarTypes.YELLOW, Past.AGRICULTURE))) {
            check(SuperiorSystemGenerator.consolidate(List.of(b, other)).size() == 2,
                    "Ineligible pair " + other.name());
        }
        check(rng == StarSystemGenerator.random, "Preparation restores native RNG");

        // Exercise the installed addStars implementation up to the first orbit roll.
        var previous = Global.getSector();
        List<String> created = new ArrayList<>();
        PlanetAPI[] pair = new PlanetAPI[2];
        var binary = mock(StarSystemAPI.class, (m, args) -> switch (m) {
            case "setType" -> {
                check(args[0] == StarSystemType.BINARY_FAR, "Expected a wide binary");
                yield null;
            }
            case "getLocation" -> position;
            case "initStar" -> sun((String) args[1], (float) args[2]);
            case "addPlanet" -> sun((String) args[3], (float) args[5]);
            case "setStar" -> pair[0] = (PlanetAPI) args[0];
            case "setSecondary" -> pair[1] = (PlanetAPI) args[0];
            default -> null;
        });
        try {
            Global.setSector(mock(SectorAPI.class, (m,args) -> {
                if (!m.equals("createStarSystem")) return null;
                created.add((String) args[0]);
                return binary;
            }));
            maps.get(1).create("test", new Vector2f());
            throw new AssertionError("Missed orbit roll");
        } catch (RuntimeException e) {
            if (e != outerOrbits) throw e;
        } finally {
            Global.setSector(previous);
        }
        check(created.equals(List.of("B")) && position.x == b.x() && position.y == b.y(),
                "Create just the retained map");
        check(pair[0].getTypeId().equals(b.primary()) && pair[1].getTypeId().equals(c.primary()),
                "Both rolled stars on one map with the reserved primary intact");
        check(rng == StarSystemGenerator.random, "Binary generation restores native RNG");
    }

    private static void checkSectors() {
        int merges = 0, changed = 0, min = 30, max = 0;
        for (int n = 0; n < 1000; n++) {
            String seed = "Orion-" + n;
            var plans = OrionFrontier.layout(seed, List.of());
            var maps = SuperiorSystemGenerator.consolidate(plans);
            var retained = maps.stream().map(gen -> gen.plan).toList();
            check(retained.equals(SuperiorSystemGenerator.consolidate(plans).stream().map(gen -> gen.plan).toList()),
                    "Consolidation must be deterministic");
            for (var plan : plans) {
                if (plan.feature() != null || StarTypes.YELLOW.equals(plan.primary()) || StarTypes.ORANGE.equals(plan.primary()))
                    check(retained.contains(plan), "Lost a reserved world layout");
            }
            var offsets = retained.stream().map(p -> new Vector2f(p.x(), p.y())).toList();
            var threats = OrionFrontier.threatSystems(seed, offsets);
            check(threats.size() >= 3 && threats.size() <= 5 && threats.stream().allMatch(i -> i < maps.size()),
                    "Threat patrols must use final maps");
            merges += plans.size() - maps.size();
            if (maps.size() < plans.size()) changed++;
            min = Math.min(min, maps.size());
            max = Math.max(max, maps.size());
        }
        check(merges > 0, "No close stars consolidated");
        System.out.printf("PASS %d wide binaries from close pairs across %d/1000 sectors, %d-%d maps.%n",
                merges, changed, min, max);
    }

    public static void main(String[] args) throws Exception {
        var prevSettings = Global.getSettings();
        var prevSector = Global.getSector();
        try {
            Global.setSettings(mock(SettingsAPI.class, (m,a) -> switch (m) {
                case "getSpec" -> specs.getOrDefault(a[0], Map.of()).get(a[1]);
                case "getAllSpecs" -> {
                    if (a[0] == CategoryGenDataSpec.class) throw outerOrbits;
                    yield List.of();
                }
                case "getAllPlanetSpecs" -> stars;
                case "getColor" -> java.awt.Color.WHITE;
                default -> null;
            }));
            var scratch = mock(StarSystemAPI.class, (m,a) -> switch (m) {
                case "getLocation" -> position;
                case "setBackgroundTextureFilename" -> background = (String)a[0];
                case "initStar" -> { primary = (String)a[1]; throw starPicked; }
                default -> null;
            });
            Global.setSector(mock(SectorAPI.class, (m,a) -> m.equals("createStarSystem") ? scratch : null));
            load();
            checkConsolidation();
            checkSectors();
            var drawn = new HashSet<String>();
            for (Past past : Past.values()) {
                var deck = new SuperiorSalvage("test");
                var repeat = new SuperiorSalvage("test");
                boolean local = Set.of(Past.PARK, Past.PENAL, Past.QUARANTINE, Past.AGRICULTURE).contains(past);
                for (int rank = 0; rank <= (local ? 0 : 4); rank++) {
                    var h = new SuperiorHistory(past, "Chios", rank);
                    for (String id : SuperiorSalvage.site(h).variants())
                        check(variants.contains(id + ".variant"), "Missing " + id);
                    for (int k = 0; k < (rank == 0 ? 6 : 3); k++) {
                        String id = deck.description(h, false);
                        check(id.equals(repeat.description(h, false)) && drawn.add(id), "Repetition " + id);
                        if (rank > 0 && past == Past.COMMERCIAL)
                            check(SuperiorSalvage.stationWidth(h) == 32 && id.contains("_commercial_outpost_"), id);
                        if (rank > 0 && past == Past.MILITARY)
                            check(SuperiorSalvage.stationWidth(h) == 76 && id.contains("_military_outpost_"), id);
                        if (rank == 0 && (past == Past.PARK || past == Past.PARADISE || past == Past.PENAL || past == Past.QUARANTINE)) {
                            String world = deck.description(h, true);
                            check(world.contains("_world_") && drawn.add(world) && world.equals(repeat.description(h, true)), "World");
                        }
                    }
                }
            }
            var deck = new SuperiorSalvage("farm");
            for (String hazard : List.of(Conditions.HIGH_GRAVITY, Conditions.INIMICAL_BIOSPHERE, Conditions.EXTREME_WEATHER))
                for (int i = 0; i < 2; i++) check(drawn.add(deck.draw("agriculture_" + hazard, 2)), hazard);
            check(drawn.equals(descriptions) && drawn.size() == 180, "Unreachable exploration description");
            var terran = world("terran", Conditions.HABITABLE);
            var giant = world("gas_giant", Conditions.VOLATILES_PLENTIFUL);
            var rock = world("barren", Conditions.ORE_RICH);
            var systems = new ArrayList<StarSystemAPI>();
            int[] groups = new int[28];
            var offsets = new ArrayList<Vector2f>();
            for (int i = 0; i < groups.length; i++) {
                int id = i;
                groups[i] = i / 4;
                offsets.add(new Vector2f(-10000 - i * 820, -4800 - (i%4) * 1000));
                systems.add(mock(StarSystemAPI.class, (m,a) -> switch (m) {
                    case "getBaseName" -> "Star" + id;
                    case "getPlanets" -> List.of(rock, giant, terran);
                    case "getJumpPoints" -> List.of();
                    default -> null;
                }));
            }
            int parks = 0, nativeStars = 0;
            var random = new Random(1425);
            for (int n = 0; n < 1000; n++) {
                String seed = Long.toString(random.nextLong());
                if (n < 20) for (var plan : OrionFrontier.layout(seed, List.of())) {
                    pick(plan);
                    if (plan.feature() != null) innerWorlds(plan);
                    nativeStars++;
                }
                Past[] reserved = new Past[groups.length];
                var histories = SuperiorHistory.assign(seed, systems, offsets, groups, reserved);
                check(Arrays.equals(histories, SuperiorHistory.assign(seed, systems, offsets, groups, reserved)), "Reroll");
                Map<Integer,String> hubs = new HashMap<>();
                Set<Past> used = EnumSet.noneOf(Past.class);
                int count = 0;
                for (int i = 0; i < groups.length; i++) {
                    var h = histories[i];
                    used.add(h.past());
                    if (h.past() == Past.PARK) { count++; check(h.rank() == 0,"Isolated park"); }
                    else check(hubs.computeIfAbsent(groups[i], g -> h.hub()).equals(h.hub()), "Different hubs");
                    var anchor = h.anchor(systems.get(i));
                    if (h.past() == Past.PARK || h.past() == Past.PARADISE) check(anchor == terran,"Garden");
                    if (h.past() == Past.MINING) check(anchor == rock, "Mine");
                    if (h.past() == Past.FUEL) check(anchor == giant, "Fuel");
                }
                check(count <= 1 && used.size() == 7 + count, "Diversity");
                parks += count;
            }
            check(parks >= 85 && parks <= 165, "Rare park " + parks);
            System.out.printf("PASS %d installed star picks, %d descriptions, all wreck variants, "
                    + "1000 fixture sectors, %d with one natural park.%n", nativeStars, drawn.size(), parks);
        } finally {
            Global.setSector(prevSector);
            Global.setSettings(prevSettings);
        }
    }
}
