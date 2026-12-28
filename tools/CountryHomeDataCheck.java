import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * External check for the Country Home test boss: the installed game's CSV
 * parser on ship_data/descriptions/mission_list, the hull and variant JSON
 * with the game's json library, slot/weapon consistency, and the mission
 * compiled by the game's Janino. Run from the mod root.
 */
public final class CountryHomeDataCheck {
    static int checks;
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError("FAIL: " + what);
        checks++;
    }
    static JSONArray csv(String path) throws Exception {
        String text = Files.readString(Path.of(path), StandardCharsets.UTF_8);
        return (JSONArray) RulesCsvValidation.nativeCsvParser().invoke(null, text);
    }
    static JSONObject row(JSONArray rows, String id) throws Exception {
        JSONObject found = null;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject r = rows.getJSONObject(i);
            if (id.equals(r.optString("id")) || id.equals(r.optString("mission"))) {
                check(found == null, "single row " + id);
                found = r;
            }
        }
        check(found != null, "row present " + id);
        return found;
    }

    private static void checkAutomation(JSONObject hull, Set<String> tags) throws Exception {
        CountryHomeCombatFixture.reset();
        var spec = CountryHomeCombatFixture.mock(com.fs.starfarer.api.combat.ShipHullSpecAPI.class,
                (n, a) -> n.equals("hasTag") && tags.contains(a[0]));
        Set<String> features = new HashSet<>();
        JSONArray mods = hull.getJSONArray("builtInMods");
        for (int i = 0; i < mods.length(); i++) features.add(mods.getString(i));
        var variant = CountryHomeCombatFixture.mock(com.fs.starfarer.api.combat.ShipVariantAPI.class,
                (n, a) -> n.equals("hasHullMod") && features.contains(a[0]));
        var core = CountryHomeCombatFixture.mock(com.fs.starfarer.api.characters.PersonAPI.class, (n, a) -> switch (n) {
            case "isAICore" -> true;
            case "getAICoreId" -> "alpha_core";
            default -> null;
        });
        var member = CountryHomeCombatFixture.mock(com.fs.starfarer.api.fleet.FleetMemberAPI.class, (n, a) -> switch (n) {
            case "getHullSpec" -> spec;
            case "getVariant" -> variant;
            case "getCaptain" -> core;
            default -> null;
        });
        var fleet = CountryHomeCombatFixture.mock(com.fs.starfarer.api.campaign.FleetDataAPI.class,
                (n, a) -> n.equals("getMembersListCopy") ? new java.util.ArrayList<>(java.util.List.of(member)) : null);
        check(com.fs.starfarer.api.util.Misc.isAutomated(member)
                && com.fs.starfarer.api.impl.hullmods.Automated.isAutomatedNoPenalty(member),
                "recognized by vanilla Automated Ship as exempt");
        check(com.fs.starfarer.api.impl.campaign.skills.BaseSkillEffectDescription.getAutomatedPoints(fleet, null) == 0f,
                "Alpha Core on Country Home costs zero automated ship points");
    }

    public static void main(String[] args) throws Exception {
        String id = "chief_navigator_country_home";
        JSONObject ship = row(csv("data/hulls/ship_data.csv"), id);
        check(ship.getString("name").equals("Country Home"), "name");
        check(ship.getString("designation").equals("Drone Battlecarrier"), "designation");
        check(ship.getString("fighter bays").equals("0"), "no fighter bays");
        String tags = ship.getString("tags");
        for (String t : new String[] {"restricted", "no_sell", "no_dealer", "no_bp_drop", "no_derelict"}) {
            check(tags.contains(t), "tag " + t);
        }
        check(!ship.getString("hints").contains("CARRIER"), "not a carrier");
        row(csv("data/strings/descriptions.csv"), id);
        String system = "chief_navigator_command_arc";
        check(ship.getString("system id").equals(system), "Command Arc fitted");
        JSONObject sys = row(csv("data/shipsystems/ship_systems.csv"), system);
        check(sys.getString("name").equals("Command Arc"), "system name");
        check(Files.exists(Path.of("../../starsector-core/" + sys.getString("icon"))), "system icon is a vanilla file");
        row(csv("data/strings/descriptions.csv"), system);
        JSONObject sysSpec = new JSONObject(Files.readString(Path.of("data/shipsystems/" + system + ".system")));
        check(sysSpec.getString("id").equals(system), "system spec id");
        check(com.fs.starfarer.api.plugins.ShipSystemStatsScriptAdvanced.class
                .isAssignableFrom(Class.forName(sysSpec.getString("statsScript"))), "system script");
        check(com.fs.starfarer.api.combat.ShipSystemAIScript.class
                .isAssignableFrom(Class.forName(sysSpec.getString("aiScript"))), "system AI");
        row(csv("data/missions/mission_list.csv"), "chief_navigator_country_home_test");

        JSONObject hull = new JSONObject(Files.readString(Path.of("data/hulls/" + id + ".ship")).replaceAll("#[^\\n]*", ""));
        check(Files.exists(Path.of(hull.getString("spriteName"))), "sprite exists");
        check(hull.getJSONArray("builtInMods").toString().contains("\"automated\""), "Automated Ship built in");
        check(ship.getInt("min crew") == 0 && ship.getInt("max crew") == 0, "zero crew");
        check(!ship.getString("hints").contains("UNBOARDABLE"), "derelict remains recoverable");
        Set<String> commandSlots = Set.of("WS 011", "WS 012");
        JSONObject builtIns = hull.getJSONObject("builtInWeapons");
        check(builtIns.length() == commandSlots.size(), "only the two Command Swarms are built in");
        Set<String> turrets = new HashSet<>();
        Set<String> locked = new HashSet<>();
        int bays = 0;
        JSONArray slots = hull.getJSONArray("weaponSlots");
        for (int i = 0; i < slots.length(); i++) {
            JSONObject s = slots.getJSONObject(i);
            if (s.getString("type").equals("BUILT_IN")) {
                String slot = s.getString("id");
                locked.add(slot);
                check(s.getString("mount").equals("TURRET") && s.getString("size").equals("LARGE")
                        && builtIns.getString(slot).equals(id + "_driver"), "fixed Command Swarm in " + slot);
            }
            if (s.getString("type").equals("LAUNCH_BAY")) bays++;
            else turrets.add(s.getString("id"));
        }
        check(locked.equals(commandSlots), "only WS 011 and WS 012 are locked against refit");
        check(turrets.size() == 24, "24 weapon slots");
        check(bays == 0, "no launch bays");
        check(hull.getJSONArray("bounds").length() % 2 == 0, "bounds pairs");

        check(ship.getInt("armor rating") == 2300 && ship.getInt("ordnance points") == 425, "armor and OP");
        JSONObject variant = new JSONObject(Files.readString(Path.of("data/variants/" + id + "_Assault.variant")));
        JSONObject recovery = new JSONObject(Files.readString(Path.of("data/variants/" + id + "_Standard.variant")));
        check(recovery.getString("variantId").equals(id + "_Standard"), "recovery ID preserved");
        for (String key : new String[]{"hullId", "fluxVents", "fluxCapacitors", "hullMods", "wings", "weaponGroups"}) {
            check(variant.get(key).toString().equals(recovery.get(key).toString()), "recovery matches Assault " + key);
        }
        check(variant.getString("hullId").equals(id), "variant hull");
        check(variant.getJSONArray("wings").length() == 0, "no wings");
        check(!variant.getJSONArray("hullMods").toString().contains("\"fragment_swarm\""), "Fragment Swarm not fitted");
        check(hull.getJSONArray("builtInMods").toString().contains("\"chief_navigator_defense_swarm\""), "Defense Swarm built in");
        JSONObject defense = row(csv("data/hullmods/hull_mods.csv"), "chief_navigator_defense_swarm");
        check(com.fs.starfarer.api.impl.combat.threat.FragmentSwarmHullmod.class
                .isAssignableFrom(Class.forName(defense.getString("script"))), "Defense Swarm is the vanilla swarm");
        check(defense.getString("desc").split("%s", -1).length == 9, "Defense Swarm description takes eight numbers");
        check(tags.contains("threat"), "base hull retains its threat tag");
        Set<String> hullTags = Set.of(tags.split(",\\s*"));
        check(hullTags.contains(com.fs.starfarer.api.impl.campaign.ids.Tags.TAG_AUTOMATED_NO_PENALTY),
                "Onslaught Mk.I exemption from automated CR penalties and fleet points");
        checkAutomation(hull, hullTags);

        // The engine reads onFireEffect only from the projectile file; in a .wpn it is ignored.
        String strip = "#[^\\n]*";
        JSONObject launcherRow = row(csv("data/weapons/weapon_data.csv"), id + "_driver");
        check(launcherRow.getString("ammo").equals("1") && launcherRow.getString("ammo/sec").equals("0.1"), "launcher: one charge, back in ten seconds");
        JSONObject launcher = new JSONObject(Files.readString(Path.of("data/weapons/" + id + "_driver.wpn")).replaceAll(strip, ""));
        check(com.fs.starfarer.api.combat.EveryFrameWeaponEffectPlugin.class
                .isAssignableFrom(Class.forName(launcher.getString("everyFrameEffect"))), "launcher limits its command swarms");
        check(!launcher.has("onFireEffect"), "no ignored onFireEffect in the .wpn");
        JSONObject shot = new JSONObject(Files.readString(Path.of("data/weapons/proj/" + launcher.getString("projectileSpecId") + ".proj")).replaceAll(strip, ""));
        check(com.fs.starfarer.api.combat.OnFireEffectPlugin.class
                .isAssignableFrom(Class.forName(shot.getString("onFireEffect"))), "command shot runs the command swarm effect");

        // Country Home's own swarm pieces.
        String swarmMod = "chief_navigator_country_home_swarm";
        check(hull.getJSONArray("builtInMods").toString().contains("\"" + swarmMod + "\""), "swarm sprite hullmod built in");
        JSONObject mod = row(csv("data/hullmods/hull_mods.csv"), swarmMod);
        check(mod != null && "chiefnavigator.hullmods.CountryHomeSwarmSprites".equals(mod.getString("script")), "swarm hullmod row and script");
        check(mod != null && "TRUE".equals(mod.getString("hiddenEverywhere")), "swarm hullmod hidden");
        Class<?> cls = Class.forName("chiefnavigator.hullmods.CountryHomeSwarmSprites");
        check(com.fs.starfarer.api.combat.HullModEffect.class.isAssignableFrom(cls), "swarm hullmod class in jar");
        String sprite = new JSONObject(Files.readString(Path.of("data/config/settings.json")))
                .getJSONObject("graphics").getJSONObject("misc").getString("chief_navigator_country_home_fragments");
        java.awt.image.BufferedImage sheet = javax.imageio.ImageIO.read(Path.of(sprite).toFile());
        check(sheet != null && sheet.getWidth() == 128 && sheet.getHeight() == 128, "swarm sheet registered, 128x128 like vanilla");
        Set<String> fitted = new HashSet<>();
        JSONArray weapons = csv("../../starsector-core/data/weapons/weapon_data.csv");
        JSONArray hullMods = csv("../../starsector-core/data/hullmods/hull_mods.csv");
        int op = variant.getInt("fluxCapacitors") + variant.getInt("fluxVents");
        JSONArray mods = variant.getJSONArray("hullMods");
        for (int i = 0; i < mods.length(); i++) {
            op += row(hullMods, mods.getString(i)).getInt("cost_capital");
        }
        JSONArray groups = variant.getJSONArray("weaponGroups");
        for (int i = 0; i < groups.length(); i++) {
            java.util.Iterator<?> keys = groups.getJSONObject(i).getJSONObject("weapons").keys();
            while (keys.hasNext()) {
                String slot = (String) keys.next();
                String weapon = groups.getJSONObject(i).getJSONObject("weapons").getString(slot);
                check(turrets.contains(slot), "live slot " + slot);
                if (locked.contains(slot)) check(builtIns.getString(slot).equals(weapon), "launcher " + slot);
                else {
                    op += row(weapons, weapon).getInt("OPs");
                    JSONObject spec = new JSONObject(Files.readString(Path.of("../../starsector-core/data/weapons/",
                            weapon + ".wpn")).replaceAll(strip, ""));
                    for (int j = 0; j < slots.length(); j++) {
                        JSONObject mount = slots.getJSONObject(j);
                        if (!slot.equals(mount.getString("id"))) continue;
                        String type = mount.getString("type"), weaponType = spec.getString("type");
                        check(type.equals(weaponType) || switch (type) {
                            case "HYBRID" -> Set.of("ENERGY", "BALLISTIC").contains(weaponType);
                            case "SYNERGY" -> Set.of("ENERGY", "MISSILE").contains(weaponType);
                            case "COMPOSITE" -> Set.of("BALLISTIC", "MISSILE").contains(weaponType);
                            case "UNIVERSAL" -> true;
                            default -> false;
                        }, weapon + " fits " + slot + " type");
                        var sizes = java.util.List.of("SMALL", "MEDIUM", "LARGE");
                        int size = sizes.indexOf(spec.getString("size"));
                        check(size >= 0 && size <= sizes.indexOf(mount.getString("size")), weapon + " fits " + slot + " size");
                    }
                }
                check(fitted.add(slot), "slot fitted once " + slot);
            }
        }
        check(fitted.equals(turrets), "all mounts filled");
        check(op == ship.getInt("ordnance points"), "Assault fit uses " + op + " OP");

        String src = Files.readString(Path.of("data/missions/chief_navigator_country_home_test/MissionDefinition.java"));
        check(src.contains(variant.getString("variantId")), "mission uses the AI fit");
        org.codehaus.janino.SimpleCompiler compiler = new org.codehaus.janino.SimpleCompiler();
        compiler.setParentClassLoader(CountryHomeDataCheck.class.getClassLoader());
        compiler.cook(src);
        Class<?> mission = compiler.getClassLoader()
                .loadClass("data.missions.chief_navigator_country_home_test.MissionDefinition");
        check(com.fs.starfarer.api.mission.MissionDefinitionPlugin.class.isAssignableFrom(mission), "mission plugin");
        System.out.println("PASS: " + checks + " Country Home checks.");
    }
}
