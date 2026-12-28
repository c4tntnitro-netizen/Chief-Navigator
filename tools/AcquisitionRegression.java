import com.fs.starfarer.api.impl.campaign.ids.Tags;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONObject;

/** Check authored distribution using the game's CSV and JSON loaders. Run from the mod root. */
public final class AcquisitionRegression {
    private static final String PREFIX = "chief_navigator_";
    private static final String SWORD = PREFIX + "longinius_shard";
    private static final String ADJUDICATOR = PREFIX + "mountable_heavy_adjudicator";

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static JSONArray csv(Path file) throws Exception {
        return (JSONArray) RulesCsvValidation.nativeCsvParser().invoke(null, Files.readString(file));
    }

    private static Set<String> tags(String value) {
        return new HashSet<>(Arrays.asList(value.trim().split(",\\s*")));
    }

    private static Map<String, Set<String>> catalog(String path) throws Exception {
        Map<String, Set<String>> items = new TreeMap<>();
        JSONArray rows = csv(Path.of("data", path));
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String id = row.getString("id");
            check(items.put(id, tags(row.optString("tags"))) == null, "Duplicate ID " + id);
        }
        return items;
    }

    private static void require(String id, Set<String> tags, String... required) {
        for (String tag : required) check(tags.contains(tag), id + " missing " + tag);
    }

    public static void main(String[] args) throws Exception {
        var weapons = catalog("weapons/weapon_data.csv");
        var wings = catalog("hulls/wing_data.csv");
        var ships = catalog("hulls/ship_data.csv");
        // The skin loader clears the base tags, so inspect each skin independently.
        try (var skins = Files.newDirectoryStream(Path.of("data/hulls/skins"), "*.skin")) {
            for (Path path : skins) {
                var spec = new JSONObject(Files.readString(path).replaceAll("(?m)\\s+#.*$", ""));
                var list = spec.getJSONArray("tags");
                var flags = new HashSet<String>();
                for (int i = 0; i < list.length(); i++) flags.add(list.getString(i).trim());
                check(ships.put(spec.getString("skinHullId"), flags) == null, "Duplicate skin " + path);
            }
        }
        Set<String> packages = new HashSet<>(Set.of("base_bp", "rare_bp"));
        for (String root : new String[]{"../../starsector-core", "."}) {
            var items = csv(Path.of(root, "data/campaign/special_items.csv"));
            for (int i = 0; i < items.length(); i++) {
                var item = items.getJSONObject(i);
                if (!item.optString("plugin").endsWith(".MultiBlueprintItemPlugin")) continue;
                String tag = item.getString("plugin params");
                if (item.getString("id").equals(PREFIX + "peregrini_package")) {
                    check(tag.equals(PREFIX + "peregrini_bp"), "Peregrinus package selector");
                    require("Peregrinus package", tags(item.getString("tags")), Tags.NO_DROP, "no_drop_salvage");
                }
                packages.add(tag);
            }
        }
        Set<String> refits = new HashSet<>();
        for (var group : java.util.List.of(ships, weapons, wings)) {
            for (var entry : group.entrySet()) {
                String id = entry.getKey();
                var flags = entry.getValue();
                require(id, flags, Tags.RESTRICTED, "no_dealer", Tags.NO_BP_DROP);
                // Budai's mountable reward retains its intended resale value.
                if (!id.equals(ADJUDICATOR)) require(id, flags, Tags.NO_SELL);
                if (group != ships) require(id, flags, Tags.NO_DROP, "no_drop_salvage");
                for (String tag : packages) {
                    if (!flags.contains(tag)) continue;
                    check(group == ships && tag.equals(PREFIX + "peregrini_bp"), id + " in " + tag);
                    refits.add(id);
                }
            }
        }
        check(refits.equals(Set.of(PREFIX+"legion_peregrini", PREFIX+"eagle_peregrini",
                PREFIX+"falcon_peregrini", PREFIX+"enforcer_peregrini")), "Unexpected package " + refits);
        require("Country Home", ships.get(PREFIX+"country_home"), Tags.NO_DERELICT);
        require("Ish", ships.get(PREFIX+"time_freeze_facet"), Tags.NO_DERELICT);
        String launcher = PREFIX + "threaxus_swarm_launcher";
        check(!weapons.get(launcher).contains(Tags.THREAT), "Wall launcher in Threat weapon pool");
        var wall = new JSONObject(Files.readString(Path.of("data/variants", PREFIX + "threaxus_wall_Standard.variant")));
        var groups = wall.getJSONArray("weaponGroups");
        Set<String> mounts = new HashSet<>();
        for (int i = 0; i < groups.length(); i++) {
            var slots = groups.getJSONObject(i).getJSONObject("weapons");
            for (String slot : JSONObject.getNames(slots)) {
                if (launcher.equals(slots.getString(slot))) mounts.add(slot);
            }
        }
        check(mounts.equals(Set.of("H1", "H2")), "Wall launcher mounts " + mounts);
        check(weapons.get(SWORD).equals(Set.of(Tags.RESTRICTED, Tags.NO_SELL, "no_dealer",
                Tags.NO_BP_DROP, Tags.NO_DROP, "no_drop_salvage", Tags.CODEX_UNLOCKABLE)),
                "Sword must remain a discovery unlock with no faction or blueprint tags");
        Set<String> fits = new HashSet<>();
        try (var paths = Files.walk(Path.of("data/variants"))) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".variant")).toList()) {
                if (Files.readString(path).contains(SWORD)) fits.add(path.getFileName().toString());
            }
        }
        check(fits.equals(Set.of(PREFIX+"time_freeze_facet_Attack.variant")), "Sword fits " + fits);
        System.out.printf("PASS %d ships/skins, %d weapons, %d wings, %d Peregrinus refits, Sword only on Ish%n",
                ships.size(), weapons.size(), wings.size(), refits.size());
    }
}
