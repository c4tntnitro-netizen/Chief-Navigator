package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.campaign.rules.RuleAPI;
import com.fs.starfarer.api.campaign.rules.RulesAPI;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.CoreReputationPlugin;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.util.Misc;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.*;
import java.util.*;

/**
 * The HEF's and Admiral Voss's combat chatter with the shipped rules,
 * the losing check, and the words and consequences of meeting an HEF patrol or salvage crew.
 */
public final class HefChatterRegression {
    static int checks;

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    static <T> T mock(Class<T> type, HefBattleEventRegression.Call call) {
        return HefBattleEventRegression.mock(type, call);
    }

    // ----- Combat --------------------------------------------------------------------------

    static final List<String> said = new ArrayList<>();
    static float clock;
    static int lossChecks;
    static boolean retreat;

    static final class Side {
        final List<FleetMemberAPI> deployed = new ArrayList<>(), reserves = new ArrayList<>(),
                disabled = new ArrayList<>(), destroyed = new ArrayList<>(), retreated = new ArrayList<>();
        final CombatTaskManagerAPI tasks = mock(CombatTaskManagerAPI.class, (n, a) ->
                n.equals("isInFullRetreat") ? (Object) retreat : null);
        final CombatFleetManagerAPI manager = mock(CombatFleetManagerAPI.class, (n, a) -> {
            switch (n) {
                case "getDeployedCopy": return new ArrayList<>(deployed);
                case "getReservesCopy": lossChecks++; return new ArrayList<>(reserves);
                case "getDisabledCopy": return new ArrayList<>(disabled);
                case "getDestroyedCopy": return new ArrayList<>(destroyed);
                case "getRetreatedCopy": return new ArrayList<>(retreated);
                case "getTaskManager": return tasks;
            }
            return null;
        });

        void lose(FleetMemberAPI member) {
            deployed.remove(member);
            disabled.add(member);
        }
    }

    static FleetMemberAPI ship(String name, float points, String hull, boolean station) {
        ShipHullSpecAPI spec = mock(ShipHullSpecAPI.class, (n, a) -> switch (n) {
            case "getBaseHullId" -> hull;
            case "hasTag" -> hull.endsWith("_peregrini") && "chief_navigator_peregrini_bp".equals(a[0]);
            default -> null;
        });
        return mock(FleetMemberAPI.class, (n, a) -> {
            switch (n) {
                case "getShipName": case "getId": return name;
                case "getCaptain": return !"Nightraptor".equals(name) ? null :
                        mock(com.fs.starfarer.api.characters.PersonAPI.class, (m, b) -> m.equals("getName")
                                ? new com.fs.starfarer.api.characters.FullName("Muratani", "Avi",
                                    com.fs.starfarer.api.characters.FullName.Gender.FEMALE) : null);
                case "getDeploymentPointsCost": return points;
                case "getHullSpec": return spec;
                case "isStation": return station;
            }
            return null;
        });
    }

    static CombatEngineAPI engine(Side enemy, Side player, List<Object> removed) {
        Map<String, Object> custom = new HashMap<>();
        CombatUIAPI ui = mock(CombatUIAPI.class, (n, a) -> {
            if (n.equals("addMessage")) { Object[] p = (Object[]) a[1]; said.add(p[1] + "" + p[3]); }
            return null;
        });
        return mock(CombatEngineAPI.class, (n, a) -> {
            switch (n) {
                case "getCustomData": return custom;
                case "getCombatUI": return ui;
                case "getFleetManager": return a[0] == FleetSide.ENEMY ? enemy.manager : player.manager;
                case "getTotalElapsedTime": return clock;
                case "removePlugin": removed.add(a[0]); break;
                case "isEntityInPlay": return true;
            }
            return null;
        });
    }

    static void run(BaseEveryFrameCombatPlugin plugin, float seconds) {
        for (float t = 0f; t < seconds; t += 0.05f) {
            clock += 0.05f;
            plugin.advance(0.05f, null);
        }
    }

    static Map<String, List<String>> lines(String trigger, Class<?> user, Set<String> tokens) throws Exception {
        List<RuleAPI> matches = new ArrayList<>();
        for (List<String> row : DialoguePortraitCoverageRegression.readRules(
                Files.readString(Path.of("data/campaign/rules.csv"))).values()) {
            if (!trigger.equals(row.get(1))) continue;
            check(row.get(2).isEmpty() && row.get(3).isEmpty() && row.get(5).isEmpty(),
                    "Combat chatter must be unconditional text: " + row.get(0));
            matches.add(mock(RuleAPI.class, (n, a) -> switch (n) {
                case "getId" -> row.get(0);
                case "getText" -> Arrays.asList(row.get(4).split("\\r?\\nOR\\r?\\n"));
                default -> null;
            }));
        }
        RulesAPI rules = mock(RulesAPI.class, (n, a) ->
                n.equals("getAllMatching") && trigger.equals(a[1]) ? matches : null);
        Global.setSector(mock(SectorAPI.class, (n, a) -> n.equals("getRules") ? rules : null));
        Map<String, List<String>> lines = HefChatter.load(trigger);
        Set<String> events = new TreeSet<>();
        for (Field field : user.getDeclaredFields()) {
            if (field.getType() != String.class || !Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true);
            String value = (String) field.get(null);
            if (value.equals(value.toLowerCase(Locale.ROOT))
                    && value.contains("_") && !value.contains("/")
                    && !value.startsWith("chief_") && !value.startsWith("$")) events.add(value);
        }
        check(events.equals(lines.keySet()), "Every event of " + trigger + " has lines: " + events + " / " + lines.keySet());
        for (String event : events) {
            boolean spoken = !event.equals(HefIntercepts.SQUADRONS) && !event.equals(VossChatter.EPITHET);
            for (String line : lines.get(event)) {
                if (spoken) check(line.startsWith("\"") && line.endsWith("\""), "Quoted speech: " + line);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\{[^}]*}?").matcher(line);
                while (m.find()) check(tokens.contains(m.group()), "Known token in: " + line);
            }
        }
        return lines;
    }

    static boolean saidBy(String speaker, List<String> from, String line) {
        for (String each : from) if (line.equals(speaker + ": " + each)) return true;
        return false;
    }

    /** Voss and the rest of the HEF are heard only with the encryption broken and Sinni aboard. */
    static void key() {
        MemoryAPI memory = new com.fs.starfarer.campaign.rules.Memory();
        boolean[] aboard = {false};
        com.fs.starfarer.api.characters.ImportantPeopleAPI people = mock(
                com.fs.starfarer.api.characters.ImportantPeopleAPI.class, (n, a) -> n.equals("getPerson")
                        ? mock(com.fs.starfarer.api.characters.PersonAPI.class, (m, b) -> null) : null);
        FleetDataAPI data = mock(FleetDataAPI.class, (n, a) -> n.equals("getOfficerData") && aboard[0]
                ? mock(com.fs.starfarer.api.characters.OfficerDataAPI.class, (m, b) -> null) : null);
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (n, a) -> n.equals("getFleetData") ? data : null);
        Global.setSector(mock(SectorAPI.class, (n, a) -> n.equals("getMemoryWithoutUpdate") ? memory
                : n.equals("getImportantPeople") ? people : null));
        memory.set(SinniBarEvent.STARTED, true);
        aboard[0] = true;
        check(!HefIntercepts.canHear(player), "Encrypted: nothing is heard, Voss included");
        VossChatter.addIfNeeded(null, null, player); // returns before it touches the battle
        memory.set(HefCommsRelays.ENCRYPTION_BROKEN, true);
        check(HefIntercepts.canHear(player), "Broken, with Sinni aboard: heard");
        aboard[0] = false;
        check(!HefIntercepts.canHear(player), "Without Sinni there is no one to listen");
    }

    static void losing() {
        Side enemy = new Side(), player = new Side();
        for (int i = 0; i < 10; i++) {
            enemy.deployed.add(ship("e" + i, 10f, "eagle", false));
            player.deployed.add(ship("p" + i, 10f, "eagle", false));
        }
        check(HefChatter.lostShare(enemy.manager) == 0f, "Nothing lost");
        for (int i = 0; i < 4; i++) enemy.lose(enemy.deployed.get(0));
        check(Math.abs(HefChatter.lostShare(enemy.manager) - 0.4f) < 0.001f, "Four of ten is 40%");
        clock = 0f;
        CombatEngineAPI engine = engine(enemy, player, new ArrayList<>());
        check(HefChatter.isEnemyLosing(engine), "40% to nothing is losing");
        int before = lossChecks;
        for (int i = 0; i < 100; i++) HefChatter.isEnemyLosing(engine);
        check(lossChecks == before, "The answer is kept, not worked out again every call");
        for (int i = 0; i < 4; i++) player.lose(player.deployed.get(0));
        clock = 10f;
        check(!HefChatter.isEnemyLosing(engine), "Even losses are not");
    }

    static void intercepts() throws Exception {
        Map<String, List<String>> lines = lines(HefIntercepts.TRIGGER, HefIntercepts.class,
                Set.of("{squadron_name}", "{random_squadron}", "{commander}", "{force}"));
        check(lines.get(HefIntercepts.SQUADRONS).contains("Terra"), "Terra is a squadron");
        Side enemy = new Side(), player = new Side();
        FleetMemberAPI voss = ship("Voss", 40f, "legion", false);
        enemy.deployed.add(voss);
        FleetMemberAPI one = ship("HSS One", 10f, "eagle", false), two = ship("HSS Two", 10f, "eagle", false);
        enemy.deployed.add(one);
        enemy.deployed.add(two);
        player.deployed.add(ship("p", 10f, "eagle", false));
        List<Object> removed = new ArrayList<>();
        CombatEngineAPI engine = engine(enemy, player, removed);
        clock = 0f;
        said.clear();
        HefIntercepts.report(engine, HefIntercepts.QSHIP, "x");
        HefIntercepts.reportStrike(engine, HefIntercepts.LRSS_ARRIVAL);
        check(said.isEmpty(), "Without the key nothing is heard");

        HefIntercepts plugin = new HefIntercepts(engine, lines, voss, null, true);
        engine.getCustomData().put("chief_navigator_hef_intercepts", plugin);
        run(plugin, 200f);
        check(said.size() >= 4 && said.size() <= 8, "Ordinary lines come every 25 to 45 seconds: " + said.size());
        for (String line : said) {
            check(saidBy("HSS One", lines.get(HefIntercepts.COMBAT), line)
                    || saidBy("HSS Two", lines.get(HefIntercepts.COMBAT), line), "Any ship but Voss's: " + line);
        }
        said.clear();
        HefIntercepts.reportStrike(engine, HefIntercepts.LRSS_ARRIVAL);
        HefIntercepts.reportStrike(engine, HefIntercepts.LRSS_DEPARTURE);
        String squadron = said.get(0).substring(0, said.get(0).indexOf(':'));
        String name = squadron.replace(" Squadron", "");
        check(lines.get(HefIntercepts.SQUADRONS).contains(name) && said.get(1).startsWith(squadron + ": ")
                && said.get(0).contains(name + " Squadron") && said.get(1).contains(name), "One callsign throughout: " + said);
        said.clear();
        for (int i = 0; i < 60; i++) HefIntercepts.reportIncoming(engine, "The Admiral", "the Admiral");
        String all = String.join("\n", said);
        check(all.contains("\"The Admiral came through!\"") && all.contains("\"It's the Admiral! About damn time!\"")
                && !all.contains("{"), "The lines name whoever is coming");

        said.clear();
        enemy.lose(one);
        boolean[] alive = {true};
        ShipAPI jumper = mock(ShipAPI.class, (n, a) -> n.equals("isAlive") ? (Object) alive[0] : null);
        HefIntercepts.watchJumpIn(engine, new ArrayList<>(List.of(jumper)));
        run(plugin, 3f);
        check(said.size() == 1 && saidBy("HSS One", lines.get(HefIntercepts.DESTROYED), said.get(0)),
                "A lost ship speaks for itself: " + said);
        alive[0] = false;
        run(plugin, 3f);
        check(said.size() == 2 && said.get(1).startsWith("HSS Two: "), "The jump-in's defeat is noticed: " + said);
        said.clear();
        enemy.lose(voss);
        run(plugin, 120f);
        for (String line : said) check(saidBy("HSS Two", lines.get(HefIntercepts.DESPERATION), line), "Losing: " + line);
        check(!said.isEmpty(), "They go on talking");
    }

    static void peregrinus() throws Exception {
        Map<String, List<String>> lines = lines(PeregriniChatter.TRIGGER, PeregriniChatter.class, Set.of());
        check(lines.get(PeregriniChatter.INTRO).size() == 6 && lines.get(PeregriniChatter.START).size() == 4,
                "Avi and the patrol have separate clear introductions");
        check(lines.keySet().equals(Set.of(PeregriniChatter.INTRO, PeregriniChatter.START)),
                "Peregrinus uses only the two open broadcasts");
        Side enemy = new Side();
        FleetMemberAPI escort = ship("Escort", 12f, "falcon", false);
        FleetMemberAPI raptor = ship("Nightraptor", 17f, HefArmadaYard.SILENT_RAPTOR_HULL, false);
        FleetMemberAPI qship = ship("Q", 20f, "chief_navigator_eagle_peregrini", false);
        FleetMemberAPI dragon = ship("Dragon", 7f, "chief_navigator_rapid_dragon", false);
        FleetMemberAPI jumper = ship("Jump", 20f, "eagle", false);
        FleetMemberAPI ordinary = ship("Ordinary HEF", 20f, "eagle", false);
        FleetDataAPI data = mock(FleetDataAPI.class, (n, a) -> n.equals("getMembersListCopy") ? List.of(escort) : null);
        FactionAPI faction = mock(FactionAPI.class, (n, a) -> n.equals("getId") ? PeregriniFleets.TEMPLATE_FACTION : null);
        CampaignFleetAPI fleet = mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
            case "getFaction" -> faction;
            case "getFleetData" -> data;
            default -> null;
        });
        BattleAPI battle = mock(BattleAPI.class, (n, a) -> n.equals("getNonPlayerSide") ? List.of(fleet) : null);
        CombatEngineAPI engine = engine(enemy, new Side(), new ArrayList<>());
        HefChatter chatter = new HefChatter(engine, lines);
        PeregriniChatter traffic = new PeregriniChatter(battle, chatter);
        check(traffic.owns(escort) && traffic.owns(raptor) && traffic.owns(qship) && traffic.owns(dragon)
                && !traffic.owns(ordinary) && !traffic.owns(jumper), "Fleet identity and combat-only hulls");

        clock = 0;
        said.clear();
        var ordinaryPatrol = new PeregriniChatter(null, chatter);
        ordinaryPatrol.landed(jumper);
        ordinaryPatrol.landed(ship("Another Eagle", 17f, HefArmadaYard.SILENT_RAPTOR_HULL, false));
        check(said.isEmpty(), "An ambush without Avi cannot broadcast her introduction");
        enemy.deployed.addAll(List.of(escort, raptor, qship, dragon, ordinary));
        lines.put(HefIntercepts.COMBAT, List.of("HEF"));
        HefIntercepts plugin = new HefIntercepts(engine, lines, null, battle, false);
        engine.getCustomData().put("chief_navigator_hef_intercepts", plugin);
        run(plugin, 4f);
        HefIntercepts.landed(engine, jumper);
        enemy.deployed.add(jumper);
        HefIntercepts.report(engine, HefIntercepts.COMBAT, "Ordinary HEF");
        run(plugin, 210f);
        check(said.get(0).startsWith("Commodore Avi: ") && said.stream().filter(l -> l.startsWith("Commodore Avi: ")).count() == 1,
                "One Avi introduction across deployment and jump");
        check(lines.get(PeregriniChatter.START).stream().anyMatch(line -> said.get(1).endsWith(line.replace("his/her", "their"))),
                "The task force start is always in plain speech");
        check(said.size() == 2, "Only the two opening hails before the HEF relay key");

        said.clear();
        plugin = new HefIntercepts(engine, lines, null, battle, true);
        engine.getCustomData().put("chief_navigator_hef_intercepts", plugin);
        HefIntercepts.landed(engine, jumper);
        for (int i = 0; i < 30; i++) plugin.say(HefIntercepts.COMBAT, null);
        check(said.size() == 30 && said.stream().allMatch(line -> line.endsWith(": HEF"))
                && said.stream().noneMatch(line -> line.startsWith("Commodore Avi: ")),
                "Mixed HEF and TFP groups share decoded traffic without another introduction");
        said.clear();
        enemy.deployed.remove(ordinary);
        run(plugin, 120f);
        check(said.size() >= 2 && said.stream().allMatch(line -> line.endsWith(": HEF")),
                "A pure TFP formation keeps talking after its opening hail");
        said.clear();
        enemy.deployed.clear();
        enemy.deployed.add(ship("Palatine", 30f, "station", true));
        plugin.say(HefIntercepts.COMBAT, null);
        check(said.equals(List.of("Palatine: HEF")), "A lone HEF station can transmit");
    }

    static void voss() throws Exception {
        Map<String, List<String>> lines = lines(VossChatter.TRIGGER, VossChatter.class, Set.of("{voss_epithet}"));
        Side enemy = new Side(), player = new Side();
        FleetMemberAPI flagship = ship("Voss", 40f, "legion", false);
        FleetMemberAPI home = ship("Country Home", 60f, CountryHome.HULL_ID, false);
        FleetMemberAPI palatine = ship("Palatine", 0f, "station3", true);
        enemy.deployed.add(flagship);
        for (int i = 0; i < 10; i++) enemy.deployed.add(ship("e" + i, 10f, "eagle", false));
        player.deployed.add(ship("p", 10f, "eagle", false));
        List<Object> removed = new ArrayList<>();
        CombatEngineAPI engine = engine(enemy, player, removed);
        clock = 0f;
        said.clear();
        VossChatter plugin = new VossChatter(engine, lines, flagship, true, true);
        engine.getCustomData().put("chief_navigator_voss_chatter", plugin);
        enemy.deployed.add(palatine);
        run(plugin, 8f);
        check(said.size() == 2 && saidBy(VossChatter.SPEAKER, lines.get(VossChatter.INTRO), said.get(0))
                && saidBy(VossChatter.SPEAKER, lines.get(VossChatter.PALATINE), said.get(1)), "Arrival, then Palatine: " + said);
        said.clear();
        enemy.deployed.add(home);
        run(plugin, 5f);
        check(said.equals(List.of("Admiral Voss: \"Engage with experimental weapon Epsilon.\"")), "Country Home: " + said);
        said.clear();
        run(plugin, 200f);
        check(said.size() >= 4 && said.size() <= 8, "Orders every 25 to 45 seconds: " + said.size());
        for (String line : said) {
            check(!line.contains("{"), "Filled in: " + line);
            String plain = line.replace("coward", "{voss_epithet}");
            check(saidBy(VossChatter.SPEAKER, lines.get(VossChatter.COMBAT), plain), "Holding his own: " + line);
        }
        said.clear();
        enemy.lose(palatine);
        run(plugin, 16f);
        List<String> grief = new ArrayList<>();
        for (String line : lines.get(VossChatter.PALATINE_LOST)) grief.add("Admiral Voss: " + line);
        check(said.size() >= 4 && said.subList(0, 4).equals(grief), "Palatine's fall, in order and once: " + said);
        run(plugin, 40f);
        check(Collections.frequency(said, grief.get(0)) == 1, "Only once");
        said.clear();
        enemy.lose(home);
        for (int i = 0; i < 4; i++) enemy.lose(enemy.deployed.get(1));
        run(plugin, 5f);
        check(said.get(0).contains("incompetent machine"), "Country Home falls: " + said);
        said.clear();
        run(plugin, 150f);
        for (String line : said) {
            check(lines.get(VossChatter.DESPERATION).contains(line.substring("Admiral Voss: ".length())
                    .replace("Damn you, coward", "Damn you, {voss_epithet}")), "Losing: " + line);
        }
        check(said.size() >= 3, "He goes on shouting");
        said.clear();
        retreat = true;
        run(plugin, 10f);
        retreat = false;
        check(said.size() == 1 && saidBy(VossChatter.SPEAKER, lines.get(VossChatter.RETREAT),
                said.get(0).replace("coward", "{voss_epithet}")) && removed.contains(plugin), "He withdraws, then silence: " + said);

        removed.clear();
        said.clear();
        VossChatter again = new VossChatter(engine, lines, flagship, false, false);
        enemy.lose(flagship);
        run(again, 5f);
        check(said.isEmpty() && removed.contains(again), "Without his flagship there is no Voss");
    }

    // ----- Meetings ------------------------------------------------------------------------

    static final MemoryAPI sector = new com.fs.starfarer.campaign.rules.Memory();
    static boolean hostile, transponder;
    static RepLevel level = RepLevel.NEUTRAL;
    static float strength, supplies, fuel, rep;

    static CampaignFleetAPI fleet(String patrolKey, boolean beg) {
        MemoryAPI memory = new com.fs.starfarer.campaign.rules.Memory();
        if (patrolKey != null) memory.set(OrionSeededPatrols.SEEDED_PATROL_MARKER, patrolKey);
        CampaignFleetAPI fleet = mock(CampaignFleetAPI.class, (n, a) -> {
            switch (n) {
                case "getMemoryWithoutUpdate": return memory;
                case "getEffectiveStrength": return 100f;
            }
            return null;
        });
        if (beg) HefRequisitionCrews.configure(fleet, true);
        return fleet;
    }

    static String kind(CampaignFleetAPI fleet) {
        return HefPatrolHails.kindFor(fleet);
    }

    /** Each encounter fleet has 100 effective strength. */
    static void checkNeutralHails(CampaignFleetAPI fleet) {
        for (float value : new float[] {50f, 100f, 110f, 199.99f, 200f, 300f}) {
            strength = value;
            transponder = true;
            check(HefPatrolHails.IDENTIFIED_WEAKER.equals(kind(fleet)),
                    "Broadcasting always gets the identified demand at " + value);
            transponder = false;
            String expected = value >= 200f ? HefPatrolHails.NEUTRAL_STRONGER : HefPatrolHails.NEUTRAL_WEAKER;
            check(expected.equals(kind(fleet)), "Dark fleet gets a warning only at 2x or higher: " + value);
        }
    }

    static void meetings() {
        CargoAPI cargo = mock(CargoAPI.class, (n, a) -> {
            switch (n) {
                case "getSupplies": return supplies;
                case "getFuel": return fuel;
                case "removeSupplies": supplies -= (Float) a[0]; break;
                case "removeFuel": fuel -= (Float) a[0]; break;
            }
            return null;
        });
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (n, a) -> {
            switch (n) {
                case "getEffectiveStrength": return strength;
                case "isTransponderOn": return transponder;
                case "getCargo": return cargo;
                case "isPlayerFleet": return true;
            }
            return null;
        });
        FactionAPI hef = mock(FactionAPI.class, (n, a) -> {
            switch (n) {
                case "getId": return HegemonyExpeditionFaction.ID;
                case "isHostileTo": return hostile;
                case "getRelationshipLevel": return level;
            }
            return null;
        });
        Global.setSector(mock(SectorAPI.class, (n, a) -> {
            switch (n) {
                case "getMemoryWithoutUpdate": return sector;
                case "getPlayerFleet": return player;
                case "getFaction": return hef;
                case "adjustPlayerReputation":
                    rep += ((CoreReputationPlugin.CustomRepImpact)
                            ((CoreReputationPlugin.RepActionEnvelope) a[0]).param).delta;
            }
            return null;
        }));
        TextPanelAPI text = mock(TextPanelAPI.class, (n, a) -> null);

        for (String key : new String[] {"alpha_hegemony", "pagasae_hegemony"}) {
            CampaignFleetAPI patrol = fleet(key, false);
            checkNeutralHails(patrol);
            strength = 50f;
            sector.set(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE, true);
            check(kind(patrol) == null, "A paid certificate holds");
            sector.unset(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE);
            level = RepLevel.FAVORABLE;
            check(HefPatrolHails.NEUTRAL_WEAKER.equals(kind(patrol)), "old favorable saves use neutral hails");
            level = RepLevel.NEUTRAL;
            hostile = true;
            check(HefPatrolHails.HOSTILE_WEAKER.equals(kind(patrol)), "hostile, weaker");
            patrol.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE, true);
            check(HefPatrolHails.begin(patrol) && HefPatrolHails.HOSTILE_WEAKER.equals(
                    patrol.getMemoryWithoutUpdate().get(HefPatrolHails.KIND))
                    && !patrol.getMemoryWithoutUpdate().getBoolean(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE),
                    "They mean it: the player cannot simply leave");
            check(kind(patrol) == null && !HefPatrolHails.begin(patrol), "One talk a week");
            strength = 200f;
            check(HefPatrolHails.HOSTILE_STRONGER.equals(kind(fleet(key, false))), "hostile, stronger");
            hostile = false;
        }
        check(kind(fleet("alpha_foxtrot", false)) == null && kind(fleet(null, false)) == null, "Other HEF fleets keep their own talk");

        CampaignFleetAPI salvage = fleet(null, false);
        HefRequisitionCrews.configure(salvage, false);
        checkNeutralHails(salvage);
        // Avici and Anatolia.
        for (boolean on : new boolean[] {true, false}) {
            for (boolean angry : new boolean[] {true, false}) {
                transponder = on;
                hostile = angry;
                strength = 50f;
                check(HefPatrolHails.DESPERATE_WEAKER.equals(kind(fleet(null, true))), "They turn on a weaker fleet whatever it is to them");
                strength = 200f;
                check(HefPatrolHails.DESPERATE_STRONGER.equals(kind(fleet(null, true))), "and beg a stronger one");
            }
        }
        strength = 50f;
        CampaignFleetAPI crew = fleet(null, true);
        MemoryAPI memory = crew.getMemoryWithoutUpdate();
        memory.set(HegemonyExpeditionQuest.MET_NON_HOSTILE, true);
        HefPatrolHails.begin(crew);
        check(memory.getBoolean(MemFlags.MEMORY_KEY_MAKE_HOSTILE) && memory.getBoolean(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE)
                && !memory.getBoolean(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE)
                && !memory.getBoolean(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE)
                && !memory.getBoolean(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE), "The crew attacks");
        check(!memory.getBoolean(HegemonyExpeditionQuest.MET_NON_HOSTILE)
                && memory.getBoolean(MemFlags.MEMORY_KEY_NO_REP_IMPACT), "Defending yourself starts no war");
        check(!HefRequisitionCrews.canAsk(crew), "It does not beg afterwards");

        // Stores.
        supplies = 400f;
        fuel = 200f;
        check(HefPatrolHails.handOver(text, 0.25f, 0.75f) == 250 && supplies == 300f && fuel == 50f, "Hiding supplies");
        check(rep == 0f, "earns nothing");
        check(HefPatrolHails.handOver(text, 1f, 1f) == 350 && supplies == 0f && fuel == 0f, "Everything");
        check(rep == 0f, "Handing over everything gives no reputation");
        strength = 200f;
        CampaignFleetAPI beggar = fleet(null, true);
        check(!HefPatrolHails.giveToCrew(beggar, text), "An empty hold gives nothing");
        supplies = 150f;
        fuel = 150f;
        check(HefPatrolHails.giveToCrew(beggar, text) && supplies == 50f && fuel == 50f
                && rep == 0f, "A gift consumes the supplies and fuel without granting reputation");
        check(kind(beggar) == null, "The crew accepts the gift and leaves");
    }

    public static void main(String[] args) throws Exception {
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n, a) ->
                n.equals("getColor") ? java.awt.Color.WHITE : n.equals("getCommoditySpec")
                        ? mock(com.fs.starfarer.api.campaign.econ.CommoditySpecAPI.class,
                                (m, b) -> m.equals("getLowerCaseName") ? "stores" : null) : null));
        key();
        losing();
        intercepts();
        peregrinus();
        voss();
        meetings();
        System.out.println("PASS HefChatterRegression (" + checks + " checks)");
    }
}
