package chiefnavigator.quest;

import chiefnavigator.skills.AdeptOfTheStarsSkill;
import chiefnavigator.skills.AdeptOfTheWavesSkill;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.FactoryAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.econ.EconomyAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.characters.OfficerDataAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.characters.SkillSpecAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.impl.campaign.OfficerLevelupPluginImpl;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.skills.Helmsmanship;
import com.fs.starfarer.api.impl.campaign.skills.SystemsExpertise;
import java.awt.Color;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Headless stat stacking, native skill loading, and recruited-officer continuity.
 * Run in a separate JVM with -Xverify:none for the game's obfuscated classes.
 */
public final class SinniOfficerSkillsRegression {
    interface Call { Object invoke(String name, Object[] args); }

    static <T> T mock(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),
                new Class<?>[] {type}, (proxy, method, args) -> {
                    if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                    if (method.getName().equals("equals")) return proxy == args[0];
                    Object result = call.invoke(method.getName(), args);
                    if (result != null) return result;
                    Class<?> returns = method.getReturnType();
                    if (returns == boolean.class) return false;
                    if (returns == int.class) return 0;
                    if (returns == float.class) return 0f;
                    if (returns == long.class) return 0L;
                    if (returns == double.class) return 0d;
                    return null;
                }));
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void near(float expected, float actual, String message) {
        check(Math.abs(expected - actual) < 0.0001f,
                message + ": expected " + expected + ", got " + actual);
    }

    static final class ShipStats {
        final Map<String, MutableStat> mutable = new HashMap<>();
        final Map<String, StatBonus> bonuses = new HashMap<>();
        final MutableShipStatsAPI stats = mock(MutableShipStatsAPI.class, (name, args) -> {
            if (name.startsWith("getSystem")) {
                return bonuses.computeIfAbsent(name, key -> new StatBonus());
            }
            return mutable.computeIfAbsent(name, key -> new MutableStat(
                    name.equals("getAllowZeroFluxAtAnyLevel") ? 0f : 100f));
        });
    }

    static void testUpgrades() {
        HullSize[] sizes = {HullSize.FRIGATE, HullSize.DESTROYER, HullSize.CRUISER, HullSize.CAPITAL_SHIP};
        float[] speeds = {140, 80, 60, 50};
        for (int i = 0; i < sizes.length; i++) {
            MutableShipStatsAPI stats = new ShipStats().stats;
            String waves = AdeptOfTheWavesSkill.UPGRADED_ID, stars = AdeptOfTheStarsSkill.UPGRADED_ID;
            new AdeptOfTheWavesSkill.Odysseus().apply(stats, sizes[i], waves, 1);
            near(200, stats.getAcceleration().getModifiedValue(), "Odysseus acceleration");
            near(200, stats.getMaxTurnRate().getModifiedValue(), "Odysseus maneuverability");
            near(300, stats.getTurnAcceleration().getModifiedValue(), "Odysseus turn acceleration");
            near(100 + speeds[i], stats.getMaxSpeed().getModifiedValue(), "Odysseus speed");
            new AdeptOfTheWavesSkill.Elite().apply(stats, sizes[i], waves, 2);
            near(115 + speeds[i], stats.getMaxSpeed().getModifiedValue(), "Elite speed unchanged");
            new AdeptOfTheStarsSkill.Perseus().apply(stats, sizes[i], stars, 1);
            near(70, stats.getHullDamageTakenMult().getModifiedValue(), "Perseus hull");
            near(70, stats.getArmorDamageTakenMult().getModifiedValue(), "Perseus armor");
            near(70, stats.getShieldDamageTakenMult().getModifiedValue(), "Perseus shield");
            new AdeptOfTheStarsSkill.Elite().apply(stats, sizes[i], stars, 2);
            near(1, stats.getSystemUsesBonus().computeEffective(0f), "Elite charges unchanged");
        }
    }

    static void testWaves() {
        ShipStats fixture = new ShipStats();
        MutableShipStatsAPI stats = fixture.stats;
        String id = AdeptOfTheWavesSkill.ID;
        AdeptOfTheWavesSkill.Level1 base = new AdeptOfTheWavesSkill.Level1();
        AdeptOfTheWavesSkill.Elite elite = new AdeptOfTheWavesSkill.Elite();
        base.apply(stats, HullSize.CRUISER, id, 1f);
        base.apply(stats, HullSize.CRUISER, id, 1f);
        near(150f, stats.getAcceleration().getModifiedValue(), "Waves acceleration/idempotence");
        near(150f, stats.getDeceleration().getModifiedValue(), "Waves deceleration");
        near(200f, stats.getTurnAcceleration().getModifiedValue(), "Native maneuvering convention");
        near(150f, stats.getMaxTurnRate().getModifiedValue(), "Waves turn rate");
        near(130f, stats.getMaxSpeed().getModifiedValue(), "Cruiser receives flat 30 speed");
        near(0f, stats.getAllowZeroFluxAtAnyLevel().getModifiedValue(), "Non-elite zero-flux gate");
        new Helmsmanship.Level1().apply(stats, HullSize.CRUISER, "helmsmanship", 1f);
        new Helmsmanship.Level2().apply(stats, HullSize.CRUISER, "helmsmanship", 1f);
        near(200f, stats.getAcceleration().getModifiedValue(), "Stacks with Helmsmanship");
        near(300f, stats.getTurnAcceleration().getModifiedValue(), "Stacked turn acceleration");
        near(145f, stats.getMaxSpeed().getModifiedValue(), "Flat Waves bonus stacks with vanilla percent speed");
        elite.apply(stats, HullSize.CRUISER, id, 2f);
        elite.apply(stats, HullSize.CRUISER, id, 2f);
        near(160f, stats.getMaxSpeed().getModifiedValue(), "Elite adds a separate flat speed bonus");
        near(1f, stats.getAllowZeroFluxAtAnyLevel().getModifiedValue(), "Native elite zero-flux activation");
        new Helmsmanship.Level3().apply(stats, HullSize.CRUISER, "helmsmanship", 2f);
        new Helmsmanship.Level4().apply(stats, HullSize.CRUISER, "helmsmanship", 2f);
        near(170f, stats.getMaxSpeed().getModifiedValue(), "Both elite speed bonuses stack");
        elite.unapply(stats, HullSize.CRUISER, id);
        near(155f, stats.getMaxSpeed().getModifiedValue(), "Removing Waves elite preserves base/vanilla");
        near(1f, stats.getAllowZeroFluxAtAnyLevel().getModifiedValue(), "Preserve vanilla zero-flux effect");
        base.unapply(stats, HullSize.CRUISER, id);
        near(125f, stats.getMaxSpeed().getModifiedValue(), "Full cleanup preserves vanilla speed");
        near(150f, stats.getAcceleration().getModifiedValue(), "Cleanup preserves vanilla maneuvering");

        HullSize[] sizes = {HullSize.FRIGATE, HullSize.DESTROYER, HullSize.CRUISER,
                HullSize.CAPITAL_SHIP, HullSize.FIGHTER, HullSize.DEFAULT, null};
        float[] speeds = {70f, 40f, 30f, 25f, 0f, 0f, 0f};
        for (int i = 0; i < sizes.length; i++) {
            stats = new ShipStats().stats;
            stats.getMaxSpeed().setBaseValue(200f);
            stats.getMaxSpeed().modifyPercent(id, 10f); // Obsolete own modifier must not survive refresh.
            elite.apply(stats, sizes[i], id, 2f);
            base.apply(stats, sizes[i], id, 1f);
            base.apply(stats, sizes[i], id, 1f);
            near(215f + speeds[i], stats.getMaxSpeed().getModifiedValue(),
                    "Hull-scaled speed is flat, idempotent and stacks with elite regardless of application order");
            elite.unapply(stats, sizes[i], id);
            near(200f + speeds[i], stats.getMaxSpeed().getModifiedValue(), "Elite cleanup preserves hull-scaled base");
            base.unapply(stats, sizes[i], id);
            near(200f, stats.getMaxSpeed().getModifiedValue(), "Every hull class cleans up its own speed");
        }
    }

    static void testStars() {
        ShipStats fixture = new ShipStats();
        MutableShipStatsAPI stats = fixture.stats;
        String id = AdeptOfTheStarsSkill.ID;
        AdeptOfTheStarsSkill.Level1 base = new AdeptOfTheStarsSkill.Level1();
        AdeptOfTheStarsSkill.Elite elite = new AdeptOfTheStarsSkill.Elite();
        base.apply(stats, HullSize.CRUISER, id, 1f);
        base.apply(stats, HullSize.CRUISER, id, 1f);
        near(0f, stats.getSystemUsesBonus().computeEffective(0f), "Normal Stars has no extra system charges");
        near(100f, stats.getSystemRegenBonus().computeEffective(100f), "System regen waits for elite");
        near(100f, stats.getSystemRangeBonus().computeEffective(100f), "System range waits for elite");
        near(100f, stats.getSystemCooldownBonus().computeEffective(100f), "System cooldown waits for elite");
        near(85f, stats.getArmorDamageTakenMult().getModifiedValue(), "Normal Stars protects armor");
        near(85f, stats.getHullDamageTakenMult().getModifiedValue(), "Normal Stars protects hull");
        near(85f, stats.getShieldDamageTakenMult().getModifiedValue(), "Normal Stars protects shields");
        new SystemsExpertise.Level1().apply(stats, HullSize.CRUISER, "systems_expertise", 1f);
        new SystemsExpertise.Level2().apply(stats, HullSize.CRUISER, "systems_expertise", 1f);
        new SystemsExpertise.Level3().apply(stats, HullSize.CRUISER, "systems_expertise", 1f);
        new SystemsExpertise.Level4().apply(stats, HullSize.CRUISER, "systems_expertise", 1f);
        near(1f, stats.getSystemUsesBonus().computeEffective(0f), "Normal Stars leaves vanilla charges alone");
        elite.apply(stats, HullSize.CRUISER, id, 2f);
        elite.apply(stats, HullSize.CRUISER, id, 2f);
        near(2f, stats.getSystemUsesBonus().computeEffective(0f), "Elite charge/idempotence stacks with vanilla");
        near(175f, stats.getSystemRegenBonus().computeEffective(100f), "Elite regeneration stacks");
        near(175f, stats.getSystemRangeBonus().computeEffective(100f), "Elite range stacks");
        near(44.89f, stats.getSystemCooldownBonus().computeEffective(100f), "Elite cooldown multiplies by 0.67");
        new SystemsExpertise.Level8().apply(stats, HullSize.CRUISER, "systems_expertise", 2f);
        near(76.5f, stats.getArmorDamageTakenMult().getModifiedValue(), "Elite armor protection stacks");
        near(76.5f, stats.getHullDamageTakenMult().getModifiedValue(), "Elite hull protection stacks");
        near(76.5f, stats.getShieldDamageTakenMult().getModifiedValue(), "Elite shield protection stacks");
        base.unapply(stats, HullSize.CRUISER, id);
        near(90f, stats.getArmorDamageTakenMult().getModifiedValue(), "Normal cleanup preserves vanilla damage reduction");
        near(2f, stats.getSystemUsesBonus().computeEffective(0f), "Normal cleanup leaves elite system effects");
        elite.unapply(stats, HullSize.CRUISER, id);
        near(1f, stats.getSystemUsesBonus().computeEffective(0f), "Clean up flat charges, preserve vanilla");
        near(150f, stats.getSystemRegenBonus().computeEffective(100f), "Regen cleanup");
        near(150f, stats.getSystemRangeBonus().computeEffective(100f), "Range cleanup");
        near(67f, stats.getSystemCooldownBonus().computeEffective(100f), "Cooldown cleanup");
        near(90f, stats.getArmorDamageTakenMult().getModifiedValue(), "Elite cleanup preserves vanilla");
        near(90f, stats.getHullDamageTakenMult().getModifiedValue(), "Elite hull cleanup");
        near(90f, stats.getShieldDamageTakenMult().getModifiedValue(), "Elite shield cleanup");
    }

    static MemoryAPI memory(Map<String, Object> values) {
        return mock(MemoryAPI.class, (name, args) -> {
            String key = args == null || args.length == 0 ? "" : (String) args[0];
            switch (name) {
                case "set": values.put(key, args[1]); return null;
                case "contains": return values.containsKey(key);
                case "getBoolean": return Boolean.TRUE.equals(values.get(key));
                case "getInt": return ((Number) values.getOrDefault(key, 0)).intValue();
                case "getString": return values.get(key);
                case "get": return values.get(key);
                default: return null;
            }
        });
    }

    static final class Officer {
        String portrait = "graphics/portraits/chief_navigator_sinni_v5.png";
        final Map<String, Object> saved = new HashMap<>();
        final Map<String, Float> skills = new HashMap<>();
        final MemoryAPI memory = memory(saved);
        int level = 6;
        long xp = 123456L;
        int points = 3;
        final MutableCharacterStatsAPI stats = mock(MutableCharacterStatsAPI.class, (name, args) -> {
            switch (name) {
                case "getSkillLevel": return skills.getOrDefault(args[0], 0f);
                case "setSkillLevel": skills.put((String) args[0], (Float) args[1]); return null;
                case "getLevel": return level;
                case "getXP": return xp;
                case "getPoints": return points;
                case "setLevel": level = (Integer) args[0]; return null;
                case "setXP": xp = (Long) args[0]; return null;
                case "setPoints": points = (Integer) args[0]; return null;
                default: return null;
            }
        });
        final PersonAPI person = mock(PersonAPI.class, (name, args) -> {
            if (name.equals("getId")) return SinniContact.PERSON_ID;
            if (name.equals("getPortraitSprite")) return portrait;
            if (name.equals("setPortraitSprite")) portrait = (String) args[0];
            if (name.equals("getMemoryWithoutUpdate")) return memory;
            if (name.equals("getStats")) return stats;
            return null;
        });

        Officer() {
            saved.put("$chatterChar", "chief_navigator_sinni");
            saved.put("$some_other_mod_marker", "preserve");
        }
    }

    static void testSavedOfficer() {
        Officer officer = new Officer();
        officer.skills.put("helmsmanship", 2f);
        officer.skills.put("systems_expertise", 2f);
        officer.skills.put("gunnery_implants", 1f);
        officer.saved.put(MemFlags.OFFICER_MAX_LEVEL, 6);
        Map<String, Object> saved = new HashMap<>(officer.saved);
        Map<String, Float> ordinary = new HashMap<>(officer.skills);
        SinniOfficerTraining.prepareOfficer(officer.person, false);
        check(officer.skills.equals(ordinary), "Preserve saved skills");
        check(officer.level == 6 && officer.xp == 123456L && officer.points == 3,
                "Preserve saved level, XP, and training points");
        check(officer.saved.equals(saved) && new OfficerLevelupPluginImpl().getMaxLevel(officer.person) == 6,
                "Saved officer memory and its existing level cap remain untouched");
        check("preserve".equals(officer.saved.get("$some_other_mod_marker")), "Keep other memory");
        Officer foreign = new Officer();
        foreign.saved.remove("$chatterChar");
        SinniOfficerTraining.prepareOfficer(foreign.person, true);
        check(foreign.skills.isEmpty() && !foreign.saved.containsKey(MemFlags.OFFICER_MAX_LEVEL),
                "Never edit a foreign person sharing Sinni's ID");
        SinniOfficerTraining.prepareOfficer(null, true);
        Officer fresh = new Officer();
        fresh.xp = 0L;
        fresh.points = 0;
        SinniOfficerTraining.prepareOfficer(fresh.person, true);
        check(fresh.level == 2 && fresh.skills.equals(Map.of(
                        AdeptOfTheStarsSkill.ID, 1f, AdeptOfTheWavesSkill.ID, 1f))
                        && fresh.xp == new OfficerLevelupPluginImpl().getXPForLevel(2) && fresh.points == 0
                        && new OfficerLevelupPluginImpl().getMaxLevel(fresh.person) == 8,
                "Fresh Sinni starts at level 2 with both non-elite special skills, native XP and the existing cap");
    }

    static void testRosterIdentity() {
        Officer officer = new Officer();
        Map<String, Object> sectorSaved = new HashMap<>();
        sectorSaved.put("$chief_navigator_sinni_created_v1", true);
        MemoryAPI sectorMemory = memory(sectorSaved);
        Map<String, PersonAPI> people = new HashMap<>();
        ImportantPeopleAPI important = mock(ImportantPeopleAPI.class, (name, args) -> {
            if (name.equals("getPerson")) return people.get(args[0]);
            if (name.equals("addPerson")) {
                PersonAPI person = (PersonAPI) args[0];
                people.put(person.getId(), person);
            }
            return null;
        });
        OfficerDataAPI savedOfficer = mock(OfficerDataAPI.class,
                (name, args) -> name.equals("getPerson") ? officer.person : null);
        List<OfficerDataAPI> roster = new ArrayList<>();
        roster.add(savedOfficer);
        FleetDataAPI fleetData = mock(FleetDataAPI.class, (name, args) -> {
            if (name.equals("getOfficersCopy")) return new ArrayList<>(roster);
            if (name.equals("getOfficerData")) return args[0] == officer.person && roster.contains(savedOfficer) ? savedOfficer : null;
            if (name.equals("addOfficer")) {
                check(!roster.contains(savedOfficer), "Must not duplicate saved Sinni");
                roster.add(savedOfficer);
            }
            return null;
        });
        CampaignFleetAPI fleet = mock(CampaignFleetAPI.class,
                (name, args) -> name.equals("getFleetData") ? fleetData : null);
        SectorAPI sector = mock(SectorAPI.class, (name, args) -> {
            if (name.equals("getImportantPeople")) return important;
            if (name.equals("getMemoryWithoutUpdate")) return sectorMemory;
            if (name.equals("getPlayerFleet")) return fleet;
            if (name.equals("getEconomy")) return mock(EconomyAPI.class, (key, values) -> null);
            return null;
        });
        SectorAPI prior = Global.getSector();
        try {
            Global.setSector(sector);
            check(SinniContact.getOrCreatePerson() == officer.person,
                    "Adopt the exact saved officer when ImportantPeople index is missing");
            check(people.get(SinniContact.PERSON_ID) == officer.person, "Restore index by identity");
            check("graphics/portraits/chief_navigator_sinni_v6.png".equals(officer.portrait),
                    "Refresh the saved officer's obsolete portrait path");
            officer.portrait = "graphics/portraits/chief_navigator_sinni_v5.png";
            check(SinniContact.joinPlayerFleet() == officer.person, "Reuse indexed saved officer");
            check("graphics/portraits/chief_navigator_sinni_v6.png".equals(officer.portrait),
                    "Refresh indexed Sinni on campaign load");
            check(SinniContact.joinPlayerFleet() == officer.person && roster.size() == 1,
                    "Repeated loading/recruitment cannot duplicate officers");
            check(officer.skills.isEmpty() && officer.level == 6 && officer.xp == 123456L,
                    "Real join path preserves saved progression without granting skills");
            Map<String, Object> saved = new HashMap<>(officer.saved);
            roster.clear();
            SinniContact.joinPlayerFleet();
            check(roster.size() == 1 && officer.skills.isEmpty() && officer.level == 6
                            && officer.xp == 123456L && officer.saved.equals(saved),
                    "A saved person missing from the roster must not receive new-character stats or metadata");
            officer.skills.put(AdeptOfTheStarsSkill.ID, 2f);
            officer.skills.put(AdeptOfTheWavesSkill.ID, 1f);
            SinniContact.joinPlayerFleet();
            check(officer.skills.size() == 2, "No early upgrades");
            sectorSaved.put(MenelausTrial.FINAL_DEBRIEF_COMPLETE, true);
            SinniContact.joinPlayerFleet();
            SinniContact.joinPlayerFleet();
            check(officer.stats.getSkillLevel(AdeptOfTheStarsSkill.UPGRADED_ID) == 2
                    && officer.stats.getSkillLevel(AdeptOfTheWavesSkill.UPGRADED_ID) == 1
                    && officer.stats.getSkillLevel(AdeptOfTheStarsSkill.ID) == 0
                    && officer.stats.getSkillLevel(AdeptOfTheWavesSkill.ID) == 0
                    && officer.level == 6 && officer.xp == 123456L && officer.points == 3,
                    "Completed saves replace both skills once and keep ranks and progression");
        } finally {
            Global.setSector(prior);
        }
    }

    static void testFreshCreation() {
        Officer fresh = new Officer();
        fresh.saved.clear();
        fresh.level = 1;
        fresh.xp = 0L;
        fresh.points = 0;
        Map<String, PersonAPI> people = new HashMap<>();
        ImportantPeopleAPI important = mock(ImportantPeopleAPI.class, (name, args) -> {
            if (name.equals("getPerson")) return people.get(args[0]);
            if (name.equals("addPerson")) people.put(((PersonAPI) args[0]).getId(), (PersonAPI) args[0]);
            return null;
        });
        List<OfficerDataAPI> roster = new ArrayList<>();
        FleetDataAPI data = mock(FleetDataAPI.class, (name, args) -> {
            if (name.equals("getOfficersCopy")) return new ArrayList<>(roster);
            return null;
        });
        CampaignFleetAPI fleet = mock(CampaignFleetAPI.class,
                (name, args) -> name.equals("getFleetData") ? data : null);
        SectorAPI priorSector = Global.getSector();
        FactoryAPI priorFactory = Global.getFactory();
        int[] creations = {0};
        try {
            Global.setSector(mock(SectorAPI.class, (name, args) -> {
                if (name.equals("getImportantPeople")) return important;
                if (name.equals("getMemoryWithoutUpdate")) return memory(new HashMap<>());
                if (name.equals("getPlayerFleet")) return fleet;
                return null;
            }));
            Global.setFactory(mock(FactoryAPI.class, (name, args) -> {
                if (name.equals("createPerson")) { creations[0]++; return fresh.person; }
                return null;
            }));
            check(SinniContact.getOrCreatePerson() == fresh.person && fresh.level == 2
                            && fresh.skills.equals(Map.of(AdeptOfTheStarsSkill.ID, 1f, AdeptOfTheWavesSkill.ID, 1f))
                            && fresh.xp == new OfficerLevelupPluginImpl().getXPForLevel(2),
                    "The actual person factory path installs the requested level and two special skills");
            fresh.level = 4;
            fresh.xp += 12345L;
            long xp = fresh.xp;
            fresh.skills.put("gunnery_implants", 1f);
            check(SinniContact.getOrCreatePerson() == fresh.person && creations[0] == 1
                            && fresh.level == 4 && fresh.xp == xp && fresh.skills.size() == 3,
                    "Reusing an already-created person never resets or recreates her");
        } finally {
            Global.setSector(priorSector);
            Global.setFactory(priorFactory);
        }
    }

    static void testDefinitions(Path root) throws Exception {
        for (String id : new String[] {AdeptOfTheWavesSkill.ID, AdeptOfTheStarsSkill.ID,
                AdeptOfTheWavesSkill.UPGRADED_ID, AdeptOfTheStarsSkill.UPGRADED_ID}) {
            JSONObject json = new JSONObject(Files.readString(root.resolve(
                    "data/characters/skills/" + id + ".skill")));
            check(id.equals(json.getString("id")), "Stable skill ID");
            check(json.getBoolean("permanent") && json.getBoolean("elite"),
                    "Inherent skills are permanent and support elite upgrades");
            check("PILOTED_SHIP".equals(json.getString("scope")), "Piloted ship only");
            JSONArray groups = json.getJSONArray("effectGroups");
            check(groups.length() == 2, "Separate base and elite effect groups");
            check(groups.getJSONObject(0).getInt("requiredSkillLevel") == 1
                    && groups.getJSONObject(1).getInt("requiredSkillLevel") == 2,
                    "Elite effects require purchased skill level 2");
            // Supply the native script cache without starting Starsector's campaign loader.
            @SuppressWarnings("unchecked")
            Map<String, Class<?>> scriptCache = (Map<String, Class<?>>) Class.forName(
                    "com.fs.starfarer.loading.scripts.ScriptStore").getField("void").get(null);
            for (int group = 0; group < groups.length(); group++) {
                JSONArray effects = groups.getJSONObject(group).getJSONArray("effects");
                for (int index = 0; index < effects.length(); index++) {
                    String script = effects.getJSONObject(index).getString("script");
                    scriptCache.put(script, Class.forName(script));
                }
            }
            // Native parser and effect casts catch definitions that compile but fail at game load.
            SkillSpecAPI spec = (SkillSpecAPI) Class.forName("com.fs.starfarer.loading.SkillSpec")
                    .getConstructor(JSONObject.class).newInstance(json);
            check(spec.isPermanent() && spec.isElite(), "Native skill flags");
            check(spec.getEffectsAPI().size() == 2, "Native effect loading");
            for (SkillSpecAPI.SkillEffectSpecAPI effect : spec.getEffectsAPI()) {
                check(effect.getAsShipEffect() != null, "Effect implements ShipSkillEffect");
            }
        }
        String csv = Files.readString(root.resolve("data/characters/skills/skill_data.csv"));
        for (String id : new String[] {AdeptOfTheWavesSkill.ID, AdeptOfTheStarsSkill.ID,
                AdeptOfTheWavesSkill.UPGRADED_ID, AdeptOfTheStarsSkill.UPGRADED_ID}) {
            long rows = csv.lines().filter(line -> line.startsWith(id + ",")
                    && line.contains("player_only, npc_only, no_ai_core")).count();
            check(rows == 1, "Exactly one Sinni-only registration, no random officer/player learning");
        }
        String plugin = Files.readString(root.resolve("src/chiefnavigator/ChiefNavigatorModPlugin.java"));
        check(plugin.contains("SinniContact.joinPlayerFleet();"), "Existing game-load contact hook remains available");
    }

    public static void main(String[] args) throws Exception {
        SettingsAPI prior = Global.getSettings();
        try {
            Global.setSettings(mock(SettingsAPI.class, (name, values) -> {
                if (name.equals("getColor")) return Color.CYAN;
                if (name.equals("getSpriteName") && "characters".equals(values[0])
                        && "chief_navigator_sinni".equals(values[1]))
                    return "graphics/portraits/chief_navigator_sinni_v6.png";
                if (name.equals("getFloat")) return 1f;
                if (name.equals("getPlugin") && values[0].equals("officerLevelUp")) return new OfficerLevelupPluginImpl();
                return null;
            }));
            testWaves();
            testUpgrades();
            testStars();
            testSavedOfficer();
            testRosterIdentity();
            testFreshCreation();
            testDefinitions(Path.of(args[0]));
        } finally {
            Global.setSettings(prior);
        }
        System.out.println("PASS: Sinni's inherent skills, native definitions, elite gating, "
                + "vanilla stacking/cleanup, level-8 cap, and saved-officer identity/progression.");
    }
}
