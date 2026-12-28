package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignClockAPI;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.OfficerDataAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberStatusAPI;
import com.fs.starfarer.api.impl.campaign.BattleAutoresolverPluginImpl.EngagementResultForFleetImpl;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager.RouteData;
import com.fs.starfarer.api.util.Misc;
import data.campaign.rulecmd.ChiefNavigatorHefRequisitionCMD;
import com.fs.starfarer.api.FactoryAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.combat.CollisionClass;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.CombatUIAPI;
import com.fs.starfarer.api.combat.FighterWingAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.mission.FleetSide;
import java.util.HashSet;
import java.util.Set;
import org.lwjgl.util.vector.Vector2f;
import java.awt.Color;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * December 6, 2026 HEF battle events and Muratani Avi (CN-056, CN-057, CN-058):
 * distance scaling of the strike wings and Voss's armada, the Task Force Peregrinus
 * defeat flags, Avi's capture/expedition gates, the one-shot debut cutscene script and
 * the rules.csv gates for the capture option and Sinni's hug ending; and the HEF siege of
 * Waypoint Troy (planting gates, anchorage trap, storage lock, Isa's pick of five); and
 * permanent HEF hostility, the HEF's war with the Threat and Dwellers, and the roaming
 * salvage crews' supply requisitions (CN-060); and the Long-Range Strike Group's launch
 * points, carriers, recall and departure (CN-061). December 8, 2026 (CN-062): one to three
 * Rapid Dragons by distance, each with two Broadsword, two Longbow and two Trident wings;
 * transverse jump-ins only near a planet, star or jump point; the Transverse Wake Sensor's
 * war milestones and asteroid warnings; and the Task Force Peregrinus Q-ship convoys.
 */
public final class HefBattleEventRegression {
    interface Call { Object invoke(String name, Object[] args); }

    static int failures;
    static final com.fs.starfarer.api.campaign.comm.IntelManagerAPI INTEL = mock(
            com.fs.starfarer.api.campaign.comm.IntelManagerAPI.class,
            (name, args) -> name.equals("getIntel") ? new ArrayList<>() : null);
    static final com.fs.starfarer.api.campaign.listeners.ListenerManagerAPI LISTENERS = mock(
            com.fs.starfarer.api.campaign.listeners.ListenerManagerAPI.class, (name, args) -> null);

    static <T> T mock(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),
                new Class<?>[] {type}, (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.equals("hashCode")) return System.identityHashCode(proxy);
                    if (name.equals("equals")) return proxy == args[0];
                    if (name.equals("toString")) return type.getSimpleName() + "@mock";
                    Object result = call.invoke(name, args == null ? new Object[0] : args);
                    if (result != null) return result;
                    // Every stand-in sector can hold the HEF war screen (a vanilla event Intel).
                    if (type == SectorAPI.class && name.equals("getIntelManager")) return INTEL;
                    if (type == SectorAPI.class && name.equals("getListenerManager")) return LISTENERS;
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
        if (condition) {
            System.out.println("ok   " + message);
        } else {
            failures++;
            System.out.println("FAIL " + message);
        }
    }

    static final class Memory {
        final Map<String, Object> values = new HashMap<>();
        final MemoryAPI api = mock(MemoryAPI.class, (name, args) -> {
            if (name.equals("getBoolean")) return Boolean.TRUE.equals(values.get(args[0]));
            if (name.equals("get") || name.equals("getString")) return values.get(args[0]);
            if (name.equals("getInt")) {
                Object value = values.get(args[0]);
                return value instanceof Number ? ((Number) value).intValue() : 0;
            }
            if (name.equals("contains")) return values.containsKey(args[0]);
            if (name.equals("set")) values.put((String) args[0], args[1]);
            if (name.equals("unset")) values.remove(args[0]);
            return null;
        });
    }

    /** A sector with memory, transient scripts, a player fleet and a campaign UI. */
    static final class Sector {
        final Memory memory = new Memory();
        final List<EveryFrameScript> transientScripts = new ArrayList<>();
        Object battle;
        boolean dialog;
        final CampaignFleetAPI player = mock(CampaignFleetAPI.class, (name, args) -> {
            if (name.equals("getBattle")) return battle;
            return null;
        });
        final CampaignUIAPI ui = mock(CampaignUIAPI.class, (name, args) -> {
            if (name.equals("isShowingDialog")) return dialog;
            return null;
        });
        final SectorAPI api = mock(SectorAPI.class, (name, args) -> {
            if (name.equals("getMemoryWithoutUpdate")) return memory.api;
            if (name.equals("getMemory")) return memory.api;
            if (name.equals("getPlayerFleet")) return player;
            if (name.equals("getCampaignUI")) return ui;
            if (name.equals("addTransientScript")) transientScripts.add((EveryFrameScript) args[0]);
            if (name.equals("hasTransientScript")) {
                for (EveryFrameScript script : transientScripts) {
                    if (((Class<?>) args[0]).isInstance(script)) return true;
                }
                return false;
            }
            return null;
        });

        Sector install() {
            Global.setSector(api);
            return this;
        }
    }

    public static void main(String[] args) throws Exception {
        distanceScaling();
        defeatFlags();
        aviGates();
        debutScene();
        rules();
        troySiege();
        hostilityLock();
        factionWar();
        requisitionCrews();
        lacedaemon();
        strikeLaunchPoints();
        strikeGroup();
        transverseOdds();
        transverseShips();
        transverseDetector();
        qShips();
        if (failures > 0) {
            System.out.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("PASS HefBattleEventRegression");
    }

    static void distanceScaling() {
        check(HefBattleReinforcements.dragonsFor(0f) == 3, "launch point on top of the battle sends 3 Rapid Dragons");
        check(HefBattleReinforcements.dragonsFor(HefBattleReinforcements.STRIKE_RANGE) == 1,
                "launch point at the edge of range sends 1 Rapid Dragon");
        check(HefBattleReinforcements.dragonsFor(Float.NaN) == 1, "unknown distance counts as far");
        boolean dragonsMonotonic = true;
        boolean delaysMonotonic = true;
        int lastDragons = Integer.MAX_VALUE;
        float lastStrike = -1f;
        for (float d = 0f; d <= HefBattleReinforcements.STRIKE_RANGE; d += 100f) {
            int dragons = HefBattleReinforcements.dragonsFor(d);
            float at = HefBattleReinforcements.firstWaveAt(d);
            if (dragons > lastDragons || dragons < 1 || dragons > HefBattleReinforcements.MAX_DRAGONS) dragonsMonotonic = false;
            if (at < lastStrike) delaysMonotonic = false;
            lastDragons = dragons;
            lastStrike = at;
        }
        check(dragonsMonotonic, "the Rapid Dragon count never grows with distance and stays within 1-3");
        check(delaysMonotonic, "first strike wave never comes sooner from farther away");
        check(HefBattleReinforcements.firstWaveAt(0f) == HefBattleReinforcements.STRIKE_FIRST_WAVE_MIN
                && HefBattleReinforcements.firstWaveAt(99999f) == HefBattleReinforcements.STRIKE_FIRST_WAVE_MAX,
                "first strike wave spans 30-90 seconds");
    }

    static void defeatFlags() {
        Sector sector = new Sector().install();
        HegemonyExpeditionQuest.onTaskForceDefeated();
        check(sector.memory.api.getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED),
                "Cambra's fall records Task Force Peregrinus defeated");
        check(sector.memory.api.getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED_BEFORE_ADEPT_FINAL),
                "defeat before Adept's final mission is recorded");

        sector = new Sector().install();
        sector.memory.api.set(MenelausTrial.FINAL_DEBRIEF_COMPLETE, true);
        HegemonyExpeditionQuest.onTaskForceDefeated();
        check(sector.memory.api.getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED)
                        && !sector.memory.api.getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED_BEFORE_ADEPT_FINAL),
                "defeat after Adept's final mission leaves Avi uncapturable");

        sector = new Sector().install();
        HegemonyExpeditionQuest.onTaskForceDefeated();
        sector.memory.api.set(MenelausTrial.FINAL_DEBRIEF_COMPLETE, true);
        sector.memory.api.unset(HegemonyExpeditionQuest.TFP_DEFEATED_BEFORE_ADEPT_FINAL);
        HegemonyExpeditionQuest.onTaskForceDefeated();
        check(!sector.memory.api.getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED_BEFORE_ADEPT_FINAL),
                "a second fall report changes nothing");
    }

    static void aviGates() {
        Sector sector = new Sector().install();
        check(!AviColonyQuest.isCapturable(), "the old capture at Cambra Peregrini is gone");
        sector.memory.api.set(HegemonyExpeditionQuest.TFP_DEFEATED_BEFORE_ADEPT_FINAL, true);
        check(!AviColonyQuest.isCapturable() && !AviColonyQuest.capture(),
                "an early Task Force Peregrinus defeat no longer lets her be captured");
        sector.memory.api.set(AviColonyQuest.CAPTURED, true);
        check(!AviColonyQuest.isAtIthaca(), "Avi waits for the campaign ending");
        sector.memory.api.set(HegemonyExpeditionQuest.DONE, true);
        check(AviColonyQuest.isAtIthaca(), "an arrested Avi lives at Ithaca");
        sector.memory.api.set(AviColonyQuest.EXPEDITION_SENT, true);
        check(!AviColonyQuest.isAtIthaca(), "Avi leaves Ithaca once her expedition sails");
    }

    static void debutScene() {
        Sector sector = new Sector().install();
        PeregriniDebutScene.install();
        check(sector.transientScripts.isEmpty(), "a save with no pending debut gets no script");

        PeregriniDebutScene.queue();
        PeregriniDebutScene.queue();
        check(sector.transientScripts.size() == 1
                        && sector.memory.api.getBoolean(PeregriniDebutScene.PENDING),
                "the debut queues one script and marks the scene pending");
        EveryFrameScript script = sector.transientScripts.get(0);

        sector.battle = mock(BattleAPI.class, (name, a) -> null);
        script.advance(0.1f);
        check(!script.isDone(), "the scene waits while the player is in battle");
        sector.battle = null;
        sector.dialog = true;
        script.advance(0.1f);
        check(!script.isDone(), "the scene waits for the post-battle dialog to close");

        sector.memory.api.set(PeregriniDebutScene.DONE, true);
        script.advance(0.1f);
        check(script.isDone() && !sector.memory.api.getBoolean(PeregriniDebutScene.PENDING),
                "a finished scene ends the script and clears the pending flag");

        sector = new Sector().install();
        sector.memory.api.set(PeregriniDebutScene.DONE, true);
        PeregriniDebutScene.queue();
        check(sector.transientScripts.isEmpty(), "the scene never queues twice");

        sector = new Sector().install();
        sector.memory.api.set(PeregriniDebutScene.PENDING, true);
        PeregriniDebutScene.install();
        check(sector.transientScripts.size() == 1, "a save made with the scene pending re-adds the script on load");
    }

    static void rules() throws Exception {
        String rules = new String(Files.readAllBytes(Paths.get("data/campaign/rules.csv")), StandardCharsets.UTF_8);
        String hug = row(rules, "chiefNavigatorSinniVignetteAllTypesEndSecret");
        check(hug.contains("$chiefNavigatorSinniDevouredRingPathKnown == true")
                        && hug.contains("$global.chief_navigator_avi_expedition_sent_v1"),
                "Sinni's hug ending needs both the Ring's route and Avi's expedition");
        check(row(rules, "chiefNavigatorHefCambraOptCaptureAvi").isEmpty()
                        && row(rules, "chiefNavigatorAviExpeditionOptGift").isEmpty(),
                "the old capture at Cambra and the three-ship gift are gone");
        check(row(rules, "chiefNavigatorMurataniRecruitTerms").contains("SetStoryOption chief_navigator_muratani_recruited 1")
                && row(rules, "chiefNavigatorMurataniSelectRecruited").contains("ChiefNavigatorAviCMD canRecruit"),
                "only signing Avi's contract costs a story point");
        for (String name : List.of("Next", "Next2", "Recruit")) {
            String invitation = row(rules, "chiefNavigatorMuratani" + name + "Expedition");
            check(invitation.contains("ChiefNavigatorAviCMD pathKnown") && invitation.contains("ChiefNavigatorAviCMD manifest"),
                    "Ring and manifest checks on " + name);
        }
        check(row(rules, "chiefNavigatorMurataniSelectExpedition").contains("ChiefNavigatorAviCMD ready")
                && row(rules, "chiefNavigatorIthacaAviDreamOption").isEmpty(), "no alternate route around the scan");
        check(row(rules, "chiefNavigatorKleonMenelausLeaveOption").contains("$global.chief_navigator_avi_expedition_sent_v1")
                && row(rules, "chiefNavigatorKleonMenelausLeave").contains("On leave.")
                && row(rules, "chiefNavigatorKleonMenelausLeave2").contains("Until the Strategos returns.")
                && row(rules, "chiefNavigatorKleonMenelausReturn").contains("FireAll PopulateOptions"),
                "Kleon's two responses and return to his menu after departure");
        for (String daud : new String[] {"chiefNavigatorHefQuestDaudOption", "chiefNavigatorHefQuestDaudGreeting",
                "chiefNavigatorHefQuestDaudGreetingBought"}) {
            check(row(rules, daud).contains("ChiefNavigatorHefQuestCMD standDownReady")
                    && !row(rules, daud).contains("ChiefNavigatorHefQuestCMD active"),
                    daud + " waits for a full war screen and the Aztlan ambush");
        }
        check(row(rules, "chiefNavigatorTroyBeaconMain").contains("Muratani Avi")
                        && row(rules, "chiefNavigatorTroyAnchorageTrap").contains("Muratani Avi"),
                "the Troy beacon and trap name Avi's mines");
    }

    /** The raw CSV text of one rule, from its id to the start of the next record. */
    static String row(String rules, String id) {
        int start = rules.indexOf("\n" + id + ",");
        if (start < 0) return "";
        int end = start + 1;
        boolean quoted = false;
        for (; end < rules.length(); end++) {
            char c = rules.charAt(end);
            if (c == '"') quoted = !quoted;
            else if (c == '\n' && !quoted) break;
        }
        return rules.substring(start + 1, end);
    }

    // ----- HEF siege of Waypoint Troy -----------------------------------------------------

    static final class Ship {
        final float dp;
        float baseCr;
        float crChange;
        final FleetMemberAPI api;

        Ship(float dp, float baseCr) {
            this.dp = dp;
            this.baseCr = baseCr;
            RepairTrackerAPI tracker = mock(RepairTrackerAPI.class, (name, a) -> {
                if (name.equals("getBaseCR")) return this.baseCr;
                if (name.equals("applyCREvent")) crChange += (Float) a[0];
                return null;
            });
            api = mock(FleetMemberAPI.class, (name, a) -> {
                if (name.equals("getDeploymentPointsCost")) return this.dp;
                if (name.equals("getRepairTracker")) return tracker;
                return null;
            });
        }
    }

    static FleetDataAPI fleetData(List<FleetMemberAPI> members, List<OfficerDataAPI> officers) {
        return mock(FleetDataAPI.class, (name, a) -> {
            if (name.equals("getMembersListCopy")) return new ArrayList<>(members);
            if (name.equals("addFleetMember")) members.add((FleetMemberAPI) a[0]);
            if (name.equals("removeFleetMember")) members.remove(a[0]);
            if (name.equals("getOfficersCopy")) return new ArrayList<>(officers);
            return null;
        });
    }

    static void troySiege() {
        Memory sectorMemory = new Memory();
        boolean[] hostile = {false};
        Object[] playerLocation = {null};
        List<FleetMemberAPI> playerShips = new ArrayList<>();
        List<OfficerDataAPI> officers = new ArrayList<>();
        List<FleetMemberAPI> storedShips = new ArrayList<>();
        Ship flagship = new Ship(20f, 0.7f);
        Ship lowCr = new Ship(5f, 0.1f);
        playerShips.add(flagship.api);
        playerShips.add(lowCr.api);
        float[] storedDp = {5f, 40f, 10f, 25f, 60f, 15f, 30f};
        for (float dp : storedDp) storedShips.add(new Ship(dp, 0.7f).api);

        Memory troyMemory = new Memory();
        troyMemory.api.set("$chief_navigator_troy_authored_system_v1", true);
        Memory anchorageMemory = new Memory();
        anchorageMemory.api.set("$chief_navigator_troy_departure_station_v1", true);
        FleetDataAPI storage = fleetData(storedShips, new ArrayList<>());
        CargoAPI storageCargo = mock(CargoAPI.class, (name, a) -> name.equals("getMothballedShips") ? storage : null);
        SubmarketAPI submarket = mock(SubmarketAPI.class, (name, a) -> name.equals("getCargo") ? storageCargo : null);
        MarketAPI market = mock(MarketAPI.class, (name, a) -> name.equals("getSubmarket") ? submarket : null);
        StarSystemAPI[] troyRef = new StarSystemAPI[1];
        SectorEntityToken anchorage = mock(SectorEntityToken.class, (name, a) -> {
            if (name.equals("getId")) return TroyArrivalScript.DEPARTURE_STATION_ID;
            if (name.equals("getCustomEntityType")) return "station_side00";
            if (name.equals("getMemoryWithoutUpdate")) return anchorageMemory.api;
            if (name.equals("getContainingLocation")) return troyRef[0];
            if (name.equals("getMarket")) return market;
            return null;
        });
        StarSystemAPI troy = mock(StarSystemAPI.class, (name, a) -> {
            if (name.equals("getOptionalUniqueId")) return TroyArrivalScript.SYSTEM_ID;
            if (name.equals("getMemoryWithoutUpdate")) return troyMemory.api;
            if (name.equals("getEntityById")) {
                return TroyArrivalScript.DEPARTURE_STATION_ID.equals(a[0]) ? anchorage : null;
            }
            if (name.equals("getFleets")) return new ArrayList<CampaignFleetAPI>();
            return null;
        });
        troyRef[0] = troy;
        StarSystemAPI elsewhere = mock(StarSystemAPI.class, (name, a) -> null);

        FactionAPI hef = mock(FactionAPI.class, (name, a) -> name.equals("isHostileTo") ? hostile[0] : null);
        FleetDataAPI playerData = fleetData(playerShips, officers);
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (name, a) -> {
            if (name.equals("getFleetData")) return playerData;
            if (name.equals("getContainingLocation")) return playerLocation[0];
            return null;
        });
        List<StarSystemAPI> systems = new ArrayList<>();
        systems.add(troy);
        int[] points = {7};
        List<Integer> charges = new ArrayList<>();
        var stats = mock(com.fs.starfarer.api.characters.MutableCharacterStatsAPI.class, (name, a) -> {
            if (name.equals("getStoryPoints")) return points[0];
            if (name.equals("spendStoryPoints")) {
                charges.add((Integer) a[0]);
                points[0] -= (Integer) a[0];
            }
            return null;
        });
        Global.setSector(mock(SectorAPI.class, (name, a) -> {
            if (name.equals("getMemoryWithoutUpdate")) return sectorMemory.api;
            if (name.equals("getFaction")) return HegemonyExpeditionFaction.ID.equals(a[0]) ? hef : null;
            if (name.equals("getPlayerStats")) return stats;
            if (name.equals("getPlayerFleet")) return player;
            if (name.equals("getStarSystems")) return systems;
            return null;
        }));
        MemoryAPI m = sectorMemory.api;

        TroyAnchorageSiege.sync();
        check(!m.getBoolean(TroyAnchorageSiege.PLANTED), "no siege while the HEF is not hostile");
        hostile[0] = true;
        TroyAnchorageSiege.sync();
        check(!m.getBoolean(TroyAnchorageSiege.PLANTED), "no siege before the HEF has arrived");
        m.set("$chief_navigator_hegemony_odyssey_arrived", true);
        playerLocation[0] = troy;
        TroyAnchorageSiege.sync();
        check(!m.getBoolean(TroyAnchorageSiege.PLANTED), "the siege is not planted while the player is at Waypoint Troy");
        playerLocation[0] = elsewhere;
        check(!TroyAnchorageSiege.isStorageLocked(), "storage stays open until the siege is planted");

        // plant() needs the game's fleet factory; set its state as it leaves it.
        m.set(TroyAnchorageSiege.PLANTED, true);
        m.set(TroyAnchorageSiege.TRAP_ARMED, true);
        if (!TroyAnchorageSiege.enabled()) {
            check(!TroyAnchorageSiege.isStorageLocked() && !TroyAnchorageSiege.springTrap(),
                    "legacy siege cannot lock storage or damage ships");
            TroyAnchorageSiege.sync();
            check(!m.getBoolean(TroyAnchorageSiege.PLANTED) && !m.getBoolean(TroyAnchorageSiege.TRAP_ARMED),
                    "old siege clears during hostilities");
            TroyAnchorageSiege.sync();
            check(!m.getBoolean(TroyAnchorageSiege.PLANTED), "siege stays suspended outside Troy");
            return;
        }
        check(TroyAnchorageSiege.isStorageLocked(), "a planted siege locks the anchorage's storage");
        check(TroyAnchorageSiege.springTrap(), "opening the anchorage first sets off the trap");
        check(Math.abs(flagship.crChange + TroyAnchorageSiege.TRAP_CR_LOSS) < 0.0001f
                        && Math.abs(lowCr.crChange + 0.1f) < 0.0001f,
                "every ship loses 20% combat readiness, never more than it has");
        check(!TroyAnchorageSiege.springTrap(), "the trap goes off once");
        m.set(TroyAnchorageSiege.TRAP_ARMED, true);
        TroyAnchorageSiege.readBeacon();
        check(!TroyAnchorageSiege.springTrap(), "reading the beacon first disarms the trap");

        check(TroyAnchorageSiege.isStorageLocked(), "disarming leaves the fleet locked");
        playerLocation[0] = troy;
        List<FleetMemberAPI> picks = TroyAnchorageSiege.isaCandidates(troy);
        boolean topFive = picks.size() == 5;
        float[] expected = {60f, 40f, 30f, 25f, 15f};
        for (int i = 0; topFive && i < 5; i++) {
            if (picks.get(i).getDeploymentPointsCost() != expected[i]) topFive = false;
        }
        check(topFive, "Isa offers the five highest-DP stored ships, highest first");
        check(!TroyAnchorageSiege.canIsaRetrieve(troy), "without Isa aboard there is no free retrieval");
        FleetMemberAPI smallest = storedShips.get(0);
        check(TroyAnchorageSiege.price(troy) == 1 && !TroyAnchorageSiege.retrieve(troy, smallest, 1, null)
                && charges.isEmpty(), "paid picks also reject sixth or smaller");
        check(TroyAnchorageSiege.retrieve(troy, picks.get(1), 1, null) && points[0] == 6
                && TroyAnchorageSiege.price(troy) == 2, "paid first pick costs one");
        PersonAPI isa = mock(PersonAPI.class, (name, a) -> name.equals("getId") ? "ship_trophy_isa" : null);
        officers.add(mock(OfficerDataAPI.class, (name, a) -> name.equals("getPerson") ? isa : null));
        check(TroyAnchorageSiege.canIsaRetrieve(troy), "with Isa aboard she can retrieve a ship");
        check(!TroyAnchorageSiege.retrieve(troy, smallest, 0, null), "a ship outside the five is refused");
        FleetMemberAPI top = picks.get(0);
        check(TroyAnchorageSiege.retrieve(troy, top, 0, null) && playerShips.contains(top) && !storedShips.contains(top),
                "the chosen ship moves from storage into the fleet");
        check(!TroyAnchorageSiege.canIsaRetrieve(troy) && charges.equals(List.of(1))
                && TroyAnchorageSiege.price(troy) == 2, "Isa gets one free pick without raising or resetting the price");
        check(!TroyAnchorageSiege.retrieve(troy, top, 2, null) && !TroyAnchorageSiege.retrieve(troy, smallest, 0, null)
                && !TroyAnchorageSiege.retrieve(troy, smallest, 1, null), "reject stale choices and prices");
        check(TroyAnchorageSiege.isaCandidates(troy).contains(smallest)
                && TroyAnchorageSiege.retrieve(troy, smallest, 2, null), "a new top-five list after each pick");
        check(TroyAnchorageSiege.retrieve(troy, storedShips.get(0), 4, null) && charges.equals(List.of(1, 2, 4))
                && points[0] == 0 && TroyAnchorageSiege.price(troy) == 8, "doubling per successful paid transfer");
        check(!TroyAnchorageSiege.retrieve(troy, storedShips.get(0), 8, null) && charges.size() == 3
                && storedShips.size() == 3 && TroyAnchorageSiege.isStorageLocked(), "insufficient SP leaves storage intact");

        sectorMemory.api.set(HegemonyExpeditionQuest.STOOD_DOWN, true);
        check(!TroyAnchorageSiege.isStorageLocked(), "storage unlocks as soon as the HEF stands down");
        TroyAnchorageSiege.sync();
        check(!m.getBoolean(TroyAnchorageSiege.PLANTED) && !m.getBoolean(TroyAnchorageSiege.ISA_RETRIEVED) && TroyAnchorageSiege.paidCost() == 1,
                "when hostilities cease the siege is cleared");

        try {
            String rules = new String(Files.readAllBytes(Paths.get("data/campaign/rules.csv")), StandardCharsets.UTF_8);
            check(row(rules, "chiefNavigatorTroyBeaconOptIsa").contains("$chiefNavigatorTroyIsaCanRetrieve")
                            && row(rules, "chiefNavigatorTroyBeaconIsaShip4").contains("chief_navigator_troy_isa_ship_4"),
                    "the beacon's Isa option and her five ship choices are in rules.csv");
        } catch (Exception e) {
            check(false, "rules.csv readable: " + e);
        }
    }

    // ----- Permanent hostility, the HEF's war, salvage crews (CN-060) ---------------------

    static FactionAPI hefWithRelation(float[] rel) {
        return mock(FactionAPI.class, (name, a) -> {
            if (name.equals("getRelationship")) return rel[0];
            if (name.equals("setRelationship") && Factions.PLAYER.equals(a[0])) rel[0] = (Float) a[1];
            if (name.equals("isHostileTo")) return rel[0] <= -0.5f;
            return null;
        });
    }

    static void hostilityLock() {
        Memory sectorMemory = new Memory();
        float[] rel = {-0.2f};
        FactionAPI hef = hefWithRelation(rel);
        Global.setSector(mock(SectorAPI.class, (name, a) -> {
            if (name.equals("getMemoryWithoutUpdate")) return sectorMemory.api;
            if (name.equals("getFaction")) return HegemonyExpeditionFaction.ID.equals(a[0]) ? hef : null;
            if (name.equals("getStarSystems")) return new ArrayList<StarSystemAPI>();
            return null;
        }));
        MemoryAPI m = sectorMemory.api;
        m.set(HegemonyExpeditionQuest.STARTED, true);
        HegemonyExpeditionQuest.sync(null);
        check(!m.getBoolean(HegemonyExpeditionQuest.LOCKED), "an unfriendly but not Hostile HEF is not locked");
        rel[0] = -0.1f;
        HegemonyExpeditionQuest.sync(null);
        check(rel[0] == -0.2f, "sub-hostile gains cannot erase a loss");
        rel[0] = -0.55f;
        HegemonyExpeditionQuest.sync(null);
        check(m.getBoolean(HegemonyExpeditionQuest.LOCKED), "once the HEF turns Hostile the hostility is locked");
        rel[0] = 0.3f;
        HegemonyExpeditionQuest.sync(null);
        check(rel[0] == -0.55f, "a reputation increase returns to the previous low");
        m.unset(HegemonyExpeditionQuest.LOCKED);
        m.set(HegemonyExpeditionQuest.STOOD_DOWN, true);
        rel[0] = -0.6f;
        HegemonyExpeditionQuest.sync(null);
        check(!m.getBoolean(HegemonyExpeditionQuest.LOCKED), "after Daud's stand-down nothing re-locks on its own");
    }

    static void factionWar() {
        Map<String, Float> hefRelations = new HashMap<>();
        Map<String, Float> toHef = new HashMap<>();
        FactionAPI hef = mock(FactionAPI.class, (name, a) -> {
            if (name.equals("setRelationship")) hefRelations.put((String) a[0], (Float) a[1]);
            return null;
        });
        Map<String, FactionAPI> enemies = new HashMap<>();
        for (String id : new String[] {Factions.THREAT, IthacaThreatPolicy.FACTION_ID, Factions.DWELLER, Factions.DERELICT}) {
            enemies.put(id, mock(FactionAPI.class, (name, a) -> {
                if (name.equals("setRelationship") && HegemonyExpeditionFaction.ID.equals(a[0])) {
                    toHef.put(id, (Float) a[1]);
                }
                return null;
            }));
        }
        Global.setSector(mock(SectorAPI.class, (name, a) -> name.equals("getFaction") ? enemies.get(a[0]) : null));
        HegemonyExpeditionFaction.declareWar(hef);
        boolean war = true;
        for (String id : enemies.keySet()) {
            if (!Float.valueOf(-1f).equals(hefRelations.get(id)) || !Float.valueOf(-1f).equals(toHef.get(id))) war = false;
        }
        check(war, "the HEF and the Threat, the Starving, the Dwellers and the Derelict drones are hostile both ways");
    }

    static CampaignFleetAPI crewFleet(Memory memory) {
        return mock(CampaignFleetAPI.class, (name, a) -> name.equals("getMemoryWithoutUpdate") ? memory.api : null);
    }

    static void lacedaemon() {
        MemoryAPI state = new com.fs.starfarer.campaign.rules.Memory();
        state.set(HefRequisitionCrews.HEGEMONY_ARRIVED, true);
        state.set(HefRequisitionCrews.INSTALLED, true);
        Memory systemMemory = new Memory();
        systemMemory.api.set(OdysseyExpanseSystem.GENERATED_ASHEN_VERGE, true);
        List<EveryFrameScript> scripts = new ArrayList<>();
        List<CampaignFleetAPI> local = new ArrayList<>();
        StarSystemAPI lace = mock(StarSystemAPI.class, (n, a) -> switch (n) {
            case "getOptionalUniqueId" -> OdysseyExpanseSystem.ASHEN_VERGE_ID;
            case "getMemoryWithoutUpdate" -> systemMemory.api;
            case "getScripts" -> scripts;
            case "addScript" -> scripts.add((EveryFrameScript) a[0]);
            case "removeScriptsOfClass" -> scripts.removeIf(s -> s.getClass() == a[0]);
            case "getFleets" -> local;
            default -> null;
        });
        List<CampaignFleetAPI> outside = new ArrayList<>();
        LocationAPI hyper = mock(LocationAPI.class, (n, a) -> n.equals("getFleets") ? outside : null);
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (n, a) -> n.equals("getContainingLocation") ? lace : null);
        FactionAPI hef = hefWithRelation(new float[]{-0.6f});
        CampaignClockAPI clock = mock(CampaignClockAPI.class, (n, a) -> switch (n) {
            case "getTimestamp" -> 1L;
            case "convertToDays" -> 2f;
            case "getElapsedDaysSince" -> 31f;
            default -> null;
        });
        Global.setSector(mock(SectorAPI.class, (n, a) -> switch (n) {
            case "getMemoryWithoutUpdate" -> state;
            case "getStarSystems" -> List.of(lace);
            case "getAllFactions", "getScripts" -> List.of();
            case "getFaction" -> HegemonyExpeditionFaction.ID.equals(a[0]) ? hef : null;
            case "getHyperspace" -> hyper;
            case "getPlayerFleet" -> player;
            case "getClock" -> clock;
            default -> null;
        }));
        HefRequisitionCrews.installIn(lace, OdysseyExpanseSystem.ASHEN_VERGE_ID);
        check(scripts.isEmpty(), "direct installation skips Lacedaemon");
        var old = new HefRequisitionCrews(lace, HefRequisitionCrews.KEY_PREFIX + OdysseyExpanseSystem.ASHEN_VERGE_ID, false);
        scripts.add(old);
        check(old.spawnFleet(42L) == null, "old seeds cannot inflate in Lacedaemon");

        BattleAPI[] battle = {mock(BattleAPI.class, (n, a) -> null)};
        List<Integer> retired = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            int id = i;
            MemoryAPI m = new com.fs.starfarer.campaign.rules.Memory();
            if (i < 2) m.set(HefRequisitionCrews.MARKER, true);
            if (i == 2) {
                m.set(PeregriniFleets.MARKER, true);
                Misc.setFlagWithReason(m, MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE, PeregriniFleets.FLAG_REASON, true, -1f);
            }
            if (i == 3) m.set(OdysseyStrandedFleetsScript.HEGEMONY_MARKER, true);
            local.add(mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
                case "getMemoryWithoutUpdate" -> m;
                case "getContainingLocation" -> lace;
                case "getBattle" -> id == 1 ? battle[0] : null;
                case "despawn" -> retired.add(a[0] == FleetDespawnReason.OTHER ? id : -1);
                case "isDespawning" -> retired.contains(id);
                default -> null;
            }));
        }
        HegemonyExpeditionFaction.install();
        check(scripts.isEmpty() && !HefRequisitionCrews.canAsk(local.get(0)), "saved manager removed and hails suppressed");
        HegemonyExpeditionFaction.withdrawFromLacedaemon();
        check(retired.equals(List.of(0, 2)), "withdraw an idle crew and hunter, leaving the battle and armada alone");
        battle[0] = null;
        HegemonyExpeditionFaction.withdrawFromLacedaemon();
        check(retired.equals(List.of(0, 2, 1)), "a saved crew retires safely after battle");

        var watcher = new PeregriniFleets.AmbushWatcher();
        watcher.advance(2f);
        watcher.advance(2f);
        check(!watcher.isDone() && state.contains("$chief_navigator_peregrini_hef_hostile_since"),
                "the 30-day hunt stays pending while the player is at Ithaca");
        state.set("$chief_navigator_peregrini_ambush_sent_v1", true);
        MemoryAPI hunter = new com.fs.starfarer.campaign.rules.Memory();
        hunter.set(PeregriniFleets.MARKER, true);
        Misc.setFlagWithReason(hunter, MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE, PeregriniFleets.FLAG_REASON, true, -1f);
        outside.add(mock(CampaignFleetAPI.class, (n, a) -> n.equals("getMemoryWithoutUpdate") ? hunter : null));
        Memory other = new Memory();
        other.api.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        outside.add(crewFleet(other));
        PeregriniFleets.playerChangedLocation(hyper, lace);
        PeregriniFleets.playerChangedLocation(null, lace);
        check(hunter.getBoolean(MemFlags.MEMORY_KEY_NO_JUMP), "hunter waits outside across a reload");
        PeregriniFleets.playerChangedLocation(lace, hyper);
        check(!hunter.getBoolean(MemFlags.MEMORY_KEY_NO_JUMP) && other.api.getBoolean(MemFlags.MEMORY_KEY_NO_JUMP),
                "leaving releases only the hunter's jump restriction");
    }

    static void requisitionCrews() {
        Memory sectorMemory = new Memory();
        float[] rel = {0f};
        FactionAPI hef = hefWithRelation(rel);
        float[] supplies = {500f};
        CargoAPI cargo = mock(CargoAPI.class, (name, a) -> {
            if (name.equals("getSupplies")) return supplies[0];
            if (name.equals("removeSupplies")) supplies[0] -= (Float) a[0];
            return null;
        });
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (name, a) -> name.equals("getCargo") ? cargo : null);
        Global.setSector(mock(SectorAPI.class, (name, a) -> {
            if (name.equals("getMemoryWithoutUpdate")) return sectorMemory.api;
            if (name.equals("getFaction")) return HegemonyExpeditionFaction.ID.equals(a[0]) ? hef : null;
            if (name.equals("getStarSystems")) return new ArrayList<StarSystemAPI>();
            if (name.equals("getPlayerFleet")) return player;
            return null;
        }));
        // Settings first: other mocks load vanilla classes that need them (Misc).
        CommoditySpecAPI[] spec = new CommoditySpecAPI[1];
        Global.setSettings(mock(SettingsAPI.class, (name, a) -> {
            if (name.equals("getCommoditySpec")) return spec[0];
            if (name.equals("getColor")) return Color.RED;
            if (name.equals("getFloat") && "unitsPerLightYear".equals(a[0])) return 2000f;
            return null;
        }));
        spec[0] = mock(CommoditySpecAPI.class, (name, a) -> name.equals("getLowerCaseName") ? "supplies" : null);
        MemoryAPI m = sectorMemory.api;

        HefRequisitionCrews.sync();
        check(!m.getBoolean(HefRequisitionCrews.INSTALLED), "no salvage crews before the HEF arrives");
        m.set(HefRequisitionCrews.HEGEMONY_ARRIVED, true);
        m.set(HegemonyExpeditionQuest.STOOD_DOWN, true);
        HefRequisitionCrews.sync();
        check(!m.getBoolean(HefRequisitionCrews.INSTALLED), "no salvage crews after the HEF stands down");
        m.unset(HegemonyExpeditionQuest.STOOD_DOWN);
        HefRequisitionCrews.sync();
        check(m.getBoolean(HefRequisitionCrews.INSTALLED), "the crews are installed once after the HEF arrives");

        List<EveryFrameScript> scripts = new ArrayList<>();
        StarSystemAPI avici = mock(StarSystemAPI.class, (name, a) -> {
            if (name.equals("getScripts")) return scripts;
            if (name.equals("addScript")) scripts.add((EveryFrameScript) a[0]);
            return null;
        });
        HefRequisitionCrews.installIn(avici, OdysseyExpanseSystem.MESSINA_ID);
        HefRequisitionCrews.installIn(avici, OdysseyExpanseSystem.MESSINA_ID);
        check(scripts.size() == 1 && scripts.get(0) instanceof HefRequisitionCrews, "one crew manager per system");
        check(Set.of(HefRequisitionCrews.SYSTEMS).equals(Set.of(OdysseyExpanseSystem.SYSTEM_ID,
                OdysseyExpanseSystem.SILENT_WAKE_ID, OdysseyExpanseSystem.MESSINA_ID,
                OdysseyExpanseSystem.LAST_LIGHT_ID, OdysseyExpanseSystem.DEVOURED_REACH_ID,
                OdysseyExpanseSystem.PAGASAE_ID)), "only Lacedaemon loses its salvage crews");
        check(HefRequisitionCrews.isBegSystem(OdysseyExpanseSystem.MESSINA_ID)
                        && HefRequisitionCrews.isBegSystem(OdysseyExpanseSystem.DEVOURED_REACH_ID)
                        && !HefRequisitionCrews.isBegSystem(OdysseyExpanseSystem.SYSTEM_ID),
                "crews beg in Avici and Anatolia and demand everywhere else");

        Memory demandMemory = new Memory();
        CampaignFleetAPI demand = crewFleet(demandMemory);
        HefRequisitionCrews.configure(demand, false);
        String reason = HefRequisitionCrews.REASON;
        check(Misc.flagHasReason(demandMemory.api, MemFlags.MEMORY_KEY_MAKE_HOSTILE, reason)
                        && Misc.flagHasReason(demandMemory.api, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, reason)
                        && demandMemory.api.getBoolean(MemFlags.MEMORY_KEY_NO_JUMP),
                "a demanding crew closes in hostile and stays in its system");
        Memory begMemory = new Memory();
        CampaignFleetAPI beggar = crewFleet(begMemory);
        HefRequisitionCrews.configure(beggar, true);
        check(begMemory.api.getBoolean(HefRequisitionCrews.BEG)
                        && Misc.flagHasReason(begMemory.api, MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, reason)
                        && begMemory.api.getBoolean(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE)
                        && !Misc.flagHasReason(begMemory.api, MemFlags.MEMORY_KEY_MAKE_HOSTILE, reason)
                        && !begMemory.api.getBoolean(MemFlags.WILL_HASSLE_PLAYER)
                        && Misc.flagHasReason(begMemory.api, MemFlags.MEMORY_KEY_MAKE_FLEE_PLAYER, reason),
                "Avici and Anatolia crews flee on spawn");
        begMemory.api.set(MemFlags.WILL_HASSLE_PLAYER, true);
        Misc.setFlagWithReason(begMemory.api, MemFlags.MEMORY_KEY_PURSUE_PLAYER, "hassle", true, 1f);

        check(HefRequisitionCrews.canAsk(demand) && HefRequisitionCrews.canAsk(beggar), "both kinds ask a non-hostile captain");
        rel[0] = -0.6f;
        check(!HefRequisitionCrews.canAsk(demand), "a demanding crew of a Hostile HEF does not ask");
        check(HefRequisitionCrews.canAsk(beggar), "a begging crew asks even while the HEF is Hostile");

        // Crews already in the system change behaviour when the HEF's hostility changes.
        check(!Misc.flagHasReason(demandMemory.api, MemFlags.MEMORY_KEY_MAKE_FLEE_PLAYER, reason), "a crew of a non-hostile HEF does not run");
        SectorAPI plain = Global.getSector();
        Memory alphaMemory = new Memory();
        alphaMemory.api.set("$chief_navigator_odyssey_authored_system_v1", true);
        StarSystemAPI alpha = mock(StarSystemAPI.class, (name, a) -> {
            if (name.equals("getOptionalUniqueId")) return OdysseyExpanseSystem.SYSTEM_ID;
            if (name.equals("getFleets")) return new ArrayList<>(List.of(demand, beggar));
            if (name.equals("getMemoryWithoutUpdate")) return alphaMemory.api;
            return null;
        });
        Global.setSector(mock(SectorAPI.class, (name, a) -> {
            if (name.equals("getMemoryWithoutUpdate")) return sectorMemory.api;
            if (name.equals("getFaction")) return HegemonyExpeditionFaction.ID.equals(a[0]) ? hef : null;
            if (name.equals("getStarSystems")) return new ArrayList<>(List.of(alpha));
            if (name.equals("getPlayerFleet")) return player;
            return null;
        }));
        check(OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID) == alpha, "the fixture's Alpha Odyssey is found");
        HefRequisitionCrews.sync();
        check(Misc.flagHasReason(demandMemory.api, MemFlags.MEMORY_KEY_MAKE_FLEE_PLAYER, reason)
                        && !Misc.flagHasReason(demandMemory.api, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, reason)
                        && demandMemory.api.getBoolean(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE),
                "a live crew runs from the player once the HEF is Hostile");
        check(Misc.flagHasReason(begMemory.api, MemFlags.MEMORY_KEY_MAKE_FLEE_PLAYER, reason)
                        && !begMemory.api.getBoolean(MemFlags.WILL_HASSLE_PLAYER)
                        && !Misc.flagHasReason(begMemory.api, MemFlags.MEMORY_KEY_PURSUE_PLAYER, "hassle"),
                "existing crews stop pursuit and flee");
        Memory newMemory = new Memory();
        HefRequisitionCrews.configure(crewFleet(newMemory), false);
        check(Misc.flagHasReason(newMemory.api, MemFlags.MEMORY_KEY_MAKE_FLEE_PLAYER, reason)
                        && !Misc.flagHasReason(newMemory.api, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, reason),
                "a crew that appears while the HEF is Hostile runs from the start");
        rel[0] = 0f;
        HefRequisitionCrews.sync();
        check(!Misc.flagHasReason(demandMemory.api, MemFlags.MEMORY_KEY_MAKE_FLEE_PLAYER, reason)
                        && Misc.flagHasReason(demandMemory.api, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, reason),
                "the crew goes back to demanding supplies if the HEF stops being Hostile");
        Global.setSector(plain);
        check(HefRequisitionCrews.amountFor(500f) == 50 && HefRequisitionCrews.amountFor(100f) == 20,
                "demands are 10% of supplies (at least 20)");

        List<String> paragraphs = new ArrayList<>();
        TextPanelAPI text = mock(TextPanelAPI.class, (name, a) -> {
            if (name.equals("addParagraph")) paragraphs.add((String) a[0]);
            return null;
        });
        CampaignFleetAPI[] target = {demand};
        InteractionDialogAPI dialog = mock(InteractionDialogAPI.class, (name, a) -> {
            if (name.equals("getInteractionTarget")) return target[0];
            if (name.equals("getTextPanel")) return text;
            return null;
        });
        ChiefNavigatorHefRequisitionCMD cmd = new ChiefNavigatorHefRequisitionCMD();
        Map<String, MemoryAPI> memoryMap = new HashMap<>();
        cmd.execute("t", dialog, Misc.tokenize("prepare"), memoryMap);
        check("50".equals(demandMemory.api.get(HefRequisitionCrews.AMOUNT)), "the crew states its demand when it hails");
        supplies[0] = 30f;
        check(!cmd.execute("t", dialog, Misc.tokenize("canPay"), memoryMap)
                        && !cmd.execute("t", dialog, Misc.tokenize("pay"), memoryMap),
                "a player short of the stated amount cannot pay");
        supplies[0] = 500f;
        check(cmd.execute("t", dialog, Misc.tokenize("pay"), memoryMap) && supplies[0] == 450f
                        && demandMemory.api.getBoolean(HefRequisitionCrews.PAID)
                        && !Misc.flagHasReason(demandMemory.api, MemFlags.MEMORY_KEY_MAKE_HOSTILE, reason)
                        && !paragraphs.isEmpty() && paragraphs.get(0).startsWith("Lost 50"),
                "paying hands over the supplies and the crew stands off");
        check(!cmd.execute("t", dialog, Misc.tokenize("canAsk"), memoryMap)
                        && !cmd.execute("t", dialog, Misc.tokenize("pay"), memoryMap),
                "a paid crew never asks again");
        Memory otherMemory = new Memory();
        CampaignFleetAPI other = crewFleet(otherMemory);
        HefRequisitionCrews.configure(other, false);
        check(HefRequisitionCrews.canAsk(other), "paying one crew buys nothing from another");

        m.set(HegemonyExpeditionQuest.DEFEATED, true);
        check(!HefRequisitionCrews.canAsk(other) && !HefRequisitionCrews.canAsk(beggar),
                "no requisitions once the HEF is destroyed");

        try {
            String rules = new String(Files.readAllBytes(Paths.get("data/campaign/rules.csv")), StandardCharsets.UTF_8);
            check(row(rules, "chiefNavigatorHefHailCrew").contains("$chief_navigator_hef_requisition")
                            && !rules.contains("ChiefNavigatorHefRequisitionCMD"),
                    "salvage crews use authored hails");
        } catch (Exception e) {
            check(false, "rules.csv readable: " + e);
        }
    }

    // ----- Long-Range Strike Group (CN-061) ---------------------------------------------

    static CampaignFleetAPI legionFleet(String factionId, CampaignFleetAPI player, float x) {
        FactionAPI faction = mock(FactionAPI.class, (name, a) -> name.equals("getId") ? factionId : null);
        ShipHullSpecAPI legion = mock(ShipHullSpecAPI.class, (name, a) -> name.equals("getBaseHullId") ? "legion" : null);
        FleetMemberAPI member = mock(FleetMemberAPI.class, (name, a) -> name.equals("getHullSpec") ? legion : null);
        List<FleetMemberAPI> members = new ArrayList<>();
        members.add(member);
        FleetDataAPI data = fleetData(members, new ArrayList<>());
        return mock(CampaignFleetAPI.class, (name, a) -> {
            if (name.equals("getFaction")) return faction;
            if (name.equals("isAlive")) return true;
            if (name.equals("isHostileTo")) return true;
            if (name.equals("getFleetData")) return data;
            if (name.equals("getLocation")) return new Vector2f(x, 0f);
            if (name.equals("getName")) return factionId + " Legion fleet";
            return null;
        });
    }

    static void strikeLaunchPoints() {
        Memory sectorMemory = new Memory();
        float[] rel = {-0.6f};
        FactionAPI hef = hefWithRelation(rel);
        List<CampaignFleetAPI> here = new ArrayList<>();
        LocationAPI system = mock(LocationAPI.class, (name, a) -> name.equals("getFleets") ? here : null);
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (name, a) -> {
            if (name.equals("getContainingLocation")) return system;
            if (name.equals("getLocation")) return new Vector2f(0f, 0f);
            return null;
        });
        FactionAPI hefId = mock(FactionAPI.class, (name, a) -> name.equals("getId") ? HegemonyExpeditionFaction.ID : null);
        CampaignFleetAPI hefPatrol = mock(CampaignFleetAPI.class, (name, a) -> name.equals("getFaction") ? hefId : null);
        List<CampaignFleetAPI> enemySide = new ArrayList<>();
        enemySide.add(hefPatrol);
        BattleAPI battle = mock(BattleAPI.class, (name, a) -> name.equals("getNonPlayerSide") ? enemySide : null);
        Global.setSector(mock(SectorAPI.class, (name, a) -> {
            if (name.equals("getMemoryWithoutUpdate")) return sectorMemory.api;
            if (name.equals("getFaction")) return HegemonyExpeditionFaction.ID.equals(a[0]) ? hef : null;
            if (name.equals("getStarSystems")) return new ArrayList<StarSystemAPI>();
            return null;
        }));

        here.add(legionFleet(HegemonyExpeditionFaction.ID, player, 1000f));
        check(HefBattleReinforcements.planStrike(battle, player) == null,
                "an HEF fleet's Legion does not launch the strike group");
        here.add(legionFleet(PeregriniFleets.TEMPLATE_FACTION, player, 3000f));
        HefBattleReinforcements.StrikePlan plan = HefBattleReinforcements.planStrike(battle, player);
        check(plan != null && plan.sourceName.startsWith(PeregriniFleets.TEMPLATE_FACTION),
                "a Task Force Peregrinus Legion fleet in range launches it");
        here.clear();
        here.add(legionFleet(PeregriniFleets.TEMPLATE_FACTION, player, HefBattleReinforcements.STRIKE_RANGE + 1000f));
        check(HefBattleReinforcements.planStrike(battle, player) == null, "beyond 8,000 units nothing launches");
        check(java.util.Arrays.equals(HefBattleReinforcements.STRIKE_WINGS,
                        new String[] {"broadsword_wing", "longbow_wing", "trident_wing"}),
                "the wave is Broadswords, then Longbows, then Tridents");
    }

    /** One fighter wing as the plugin sees it: its id and its attacking and returning fighters. */
    static final class Wing {
        final String id;
        final List<ShipAPI> attacking = new ArrayList<>();
        final List<FighterWingAPI.ReturningFighter> returning = new ArrayList<>();
        final FighterWingAPI api;

        Wing(String id) {
            this.id = id;
            api = mock(FighterWingAPI.class, (name, a) -> {
                if (name.equals("getWingId")) return this.id;
                if (name.equals("getWingMembers")) return attacking;
                if (name.equals("getReturning")) return returning;
                return null;
            });
        }

        void dropPayload() {
            returning.add(new FighterWingAPI.ReturningFighter(attacking.remove(0), null));
        }
    }

    /** A strike transport as the plugin sees it: stats, one wing per bay, and the calls made on it. */
    static final class Carrier {
        final String[] bays;
        final List<Wing> wings = new ArrayList<>();
        final Vector2f location;
        final float burn;
        final Map<String, MutableStat> stats = new HashMap<>();
        final StatBonus wingRange = new StatBonus();
        float pullBack;
        boolean alive = true;
        boolean hulk = false;
        boolean travelDriveOff = false;
        final ShipAPI api;

        Carrier(String[] bays, Vector2f location, float burn) {
            this.bays = bays.clone();
            this.location = new Vector2f(location);
            this.burn = burn;
            List<FighterWingAPI> all = new ArrayList<>();
            for (String id : this.bays) {
                if (id == null) continue;
                Wing wing = new Wing(id);
                wings.add(wing);
                all.add(wing.api);
            }
            MutableShipStatsAPI statsApi = mock(MutableShipStatsAPI.class, (name, a) -> {
                if (name.equals("getFighterWingRange")) return wingRange;
                if (name.startsWith("get") && MutableStat.class.equals(statType(name))) {
                    return stats.computeIfAbsent(name, k -> new MutableStat(100f));
                }
                return null;
            });
            api = mock(ShipAPI.class, (name, a) -> {
                if (name.equals("getMutableStats")) return statsApi;
                if (name.equals("getAllWings")) return all;
                if (name.equals("getOwner")) return 1;
                if (name.equals("isAlive")) return alive;
                if (name.equals("isHulk")) return hulk;
                if (name.equals("getLocation")) return this.location;
                if (name.equals("getCollisionRadius")) return 150f;
                if (name.equals("setForceCarrierPullBackTime")) pullBack = (Float) a[0];
                if (name.equals("turnOffTravelDrive")) travelDriveOff = true;
                return null;
            });
        }

        /** The first bay's wing of this type. */
        Wing wing(String id) {
            for (Wing wing : wings) {
                if (wing.id.equals(id)) return wing;
            }
            return null;
        }

        float topSpeed() {
            return statsApi().getMaxSpeed().getModifiedValue();
        }

        boolean anchored() {
            MutableShipStatsAPI s = statsApi();
            return s.getMaxSpeed().getModifiedValue() == 0f && s.getAcceleration().getModifiedValue() == 0f
                    && s.getZeroFluxSpeedBoost().getModifiedValue() == 0f
                    && s.getMaxTurnRate().getModifiedValue() == 100f;
        }

        MutableShipStatsAPI statsApi() {
            return api.getMutableStats();
        }

        static Class<?> statType(String getter) {
            try {
                return MutableShipStatsAPI.class.getMethod(getter).getReturnType();
            } catch (NoSuchMethodException e) {
                return null;
            }
        }
    }

    static ShipAPI fighterAt(float x, float y) {
        Vector2f location = new Vector2f(x, y);
        return mock(ShipAPI.class, (name, a) -> {
            if (name.equals("getLocation")) return location;
            if (name.equals("isFighter")) return true;
            if (name.equals("isAlive")) return true;
            if (name.equals("getOwner")) return 1;
            return null;
        });
    }

    static void strikeGroup() throws Exception {
        String bs = "broadsword_wing";
        String lb = "longbow_wing";
        String tr = "trident_wing";
        int bays = HefBattleReinforcements.STRIKE_WINGS.length * HefBattleReinforcements.WINGS_PER_TYPE;
        // Settings, factory and sector first: the mocks below load vanilla classes that need them.
        List<String[]> variantWings = new ArrayList<>();
        List<List<String>> variantGuns = new ArrayList<>();
        List<List<String>> variantMods = new ArrayList<>();
        List<String> variantIds = new ArrayList<>();
        Global.setSettings(mock(SettingsAPI.class, (name, a) -> {
            if (name.equals("getColor")) return Color.WHITE;
            if (name.equals("getVariant")) {
                variantIds.add((String) a[0]);
                String[] wings = new String[bays];
                variantWings.add(wings);
                List<String> guns = new ArrayList<>(java.util.Arrays.asList("WS 001", "WS 002", "WS 007", "WS 008"));
                variantGuns.add(guns);
                List<String> mods = new ArrayList<>();
                variantMods.add(mods);
                ShipVariantAPI copy = mock(ShipVariantAPI.class, (n, b) -> {
                    if (n.equals("setWingId")) wings[(Integer) b[0]] = (String) b[1];
                    if (n.equals("getNonBuiltInWeaponSlots")) return new ArrayList<>(guns);
                    if (n.equals("clearSlot")) guns.remove(b[0]);
                    if (n.equals("addPermaMod")) mods.add((String) b[0]);
                    return null;
                });
                return mock(ShipVariantAPI.class, (n, b) -> n.equals("clone") ? copy : null);
            }
            return null;
        }));
        float[] cr = {0f};
        RepairTrackerAPI tracker = mock(RepairTrackerAPI.class, (name, a) -> {
            if (name.equals("getMaxCR")) return 0.7f;
            if (name.equals("setCR")) cr[0] = (Float) a[0];
            return null;
        });
        Global.setFactory(mock(FactoryAPI.class, (name, a) -> {
            if (!name.equals("createFleetMember")) return null;
            return mock(FleetMemberAPI.class, (n, b) -> n.equals("getRepairTracker") ? tracker : null);
        }));
        FactionAPI tfp = mock(FactionAPI.class, (name, a) -> name.equals("pickRandomShipName") ? "TFP Test" : null);
        Global.setSector(mock(SectorAPI.class, (name, a) ->
                name.equals("getFaction") && PeregriniFleets.TEMPLATE_FACTION.equals(a[0]) ? tfp : null));

        float mapHeight = 10000f;
        float edgeY = mapHeight / 2f;
        float stationY = edgeY - HefStrikeWings.EDGE_INSET;
        List<ShipAPI> ships = new ArrayList<>();
        Set<Object> inPlay = new HashSet<>();
        List<Carrier> carriers = new ArrayList<>();
        List<ShipAPI> retreatOrders = new ArrayList<>();
        List<String> messages = new ArrayList<>();
        boolean[] removed = {false};
        ShipAPI enemy = mock(ShipAPI.class, (name, a) -> {
            if (name.equals("getOwner")) return 1;
            if (name.equals("isAlive")) return true;
            return null;
        });
        ships.add(enemy);
        inPlay.add(enemy);
        com.fs.starfarer.api.combat.CombatTaskManagerAPI tasks =
                mock(com.fs.starfarer.api.combat.CombatTaskManagerAPI.class, (name, a) -> {
                    if (name.equals("orderRetreat")) {
                        retreatOrders.add(((com.fs.starfarer.api.combat.DeployedFleetMemberAPI) a[0]).getShip());
                    }
                    return null;
                });
        CombatFleetManagerAPI manager = mock(CombatFleetManagerAPI.class, (name, a) -> {
            if (name.equals("getOwner")) return 1;
            if (name.equals("spawnFleetMember")) {
                Carrier carrier = new Carrier(variantWings.get(variantWings.size() - 1), (Vector2f) a[1], (Float) a[3]);
                carriers.add(carrier);
                ships.add(carrier.api);
                inPlay.add(carrier.api);
                return carrier.api;
            }
            if (name.equals("getDeployedFleetMember")) {
                ShipAPI ship = (ShipAPI) a[0];
                return mock(com.fs.starfarer.api.combat.DeployedFleetMemberAPI.class, (n, b) ->
                        n.equals("getShip") ? ship : null);
            }
            if (name.equals("getTaskManager") && Boolean.FALSE.equals(a[0])) return tasks;
            return null;
        });
        CombatUIAPI ui = mock(CombatUIAPI.class, (name, a) -> {
            if (name.equals("addMessage")) messages.add(String.valueOf(((Object[]) a[1])[1]));
            return null;
        });
        CombatEngineAPI engine = mock(CombatEngineAPI.class, (name, a) -> {
            if (name.equals("getFleetManager")) return FleetSide.ENEMY.equals(a[0]) ? manager : null;
            if (name.equals("getShips")) return new ArrayList<>(ships);
            if (name.equals("getMapHeight")) return mapHeight;
            if (name.equals("getMapWidth")) return 12000f;
            if (name.equals("getCombatUI")) return ui;
            if (name.equals("isEntityInPlay")) return inPlay.contains(a[0]);
            if (name.equals("removeEntity")) inPlay.remove(a[0]);
            if (name.equals("removePlugin")) removed[0] = true;
            return null;
        });
        // Vanilla retreat: the transport crosses its map edge and leaves the battle.
        java.util.function.Consumer<Carrier> offTheMap = carrier -> {
            inPlay.remove(carrier.api);
            ships.remove(carrier.api);
        };
        String[] fullDeck = {bs, bs, lb, lb, tr, tr};

        float gap = HefBattleReinforcements.STRIKE_GROUP_GAP;
        check(HefBattleReinforcements.STRIKE_CARRIER_VARIANT.equals("chief_navigator_rapid_dragon_Standard"),
                "the strike group flies from Rapid Dragon transports");
        check(bays == 6, "each Rapid Dragon has six bays: two of each wing type");
        HefBattleReinforcements.StrikePlan plan = new HefBattleReinforcements.StrikePlan("Cambra Peregrini", 0f);
        check(plan.dragons == 3, "point-blank, the strike group is three Rapid Dragons");
        HefStrikeWings group = new HefStrikeWings(plan);
        group.init(engine);
        List<com.fs.starfarer.api.input.InputEventAPI> none = new ArrayList<>();
        group.advance(plan.firstWaveAt - 1f, none);
        check(carriers.isEmpty() && messages.isEmpty(), "nothing happens before the strike time");
        group.advance(1.5f, none);
        check(carriers.size() == 1 && messages.size() == 1 && messages.get(0).contains("Cambra Peregrini"),
                "at the strike time the first Rapid Dragon deploys, with the launch message");
        group.advance(gap, none);
        group.advance(gap, none);
        check(carriers.size() == 3, "then the second and the third, 4 seconds apart");
        check(variantIds.size() == 3 && variantIds.stream().allMatch(
                        id -> id.equals(HefBattleReinforcements.STRIKE_CARRIER_VARIANT)),
                "each transport is built from the Rapid Dragon variant");
        boolean fullDecks = variantWings.size() == 3;
        for (String[] wings : variantWings) fullDecks &= java.util.Arrays.equals(wings, fullDeck);
        check(fullDecks, "each Rapid Dragon carries two Broadsword, two Longbow and two Trident wings");
        Carrier first = carriers.get(0);
        Carrier second = carriers.get(1);
        Carrier third = carriers.get(2);
        check(first.wings.size() == bays && first.wing(bs) != null && first.wing(lb) != null && first.wing(tr) != null,
                "all six wings fly from the one transport");
        check(Math.abs(first.location.y - edgeY) < 0.01f && first.burn == HefStrikeWings.DEPLOY_BURN,
                "the transports deploy on the enemy's map edge with vanilla's deploy burn");
        check(Math.abs(first.location.x - second.location.x) > 1000f, "the transports deploy in a row, apart");
        check(Math.abs(cr[0] - 0.7f) < 0.001f, "they deploy at maximum CR");
        boolean armed = true;
        for (List<String> guns : variantGuns) if (guns.size() != 4) armed = false;
        boolean noMods = true;
        for (List<String> mods : variantMods) if (!mods.isEmpty()) noMods = false;
        check(armed && noMods, "the transports keep their guns and get no extra hullmods");
        check(first.wingRange.computeEffective(4000f) >= 4000f + mapHeight,
                "their fighters' engagement range reaches across the map");

        // Flying in: each stops once it is EDGE_INSET inside the edge.
        check(!first.anchored() && first.topSpeed() == 100f, "a transport moves while it flies in");
        first.location.y = stationY;
        second.location.y = stationY - 50f;
        group.advance(0.5f, none);
        check(first.anchored() && first.travelDriveOff && second.anchored(),
                "past the line it stops: top speed, acceleration and zero-flux boost at zero, turning kept");
        check(!third.anchored(), "a transport still flying in keeps moving");
        group.advance(HefStrikeWings.ANCHOR_TIMEOUT, none);
        check(third.anchored(), "a transport that never reaches the line stops after ANCHOR_TIMEOUT");

        // The recall waits for every transport's bombers; the Broadsword escorts do not count.
        group.advance(1f, none);
        check(first.pullBack == 0f, "no recall before any bomber has flown");
        ShipAPI escort = fighterAt(0f, 0f);
        first.wing(bs).attacking.add(escort);
        inPlay.add(escort);
        group.advance(1f, none);
        check(first.pullBack == 0f, "Broadsword escorts in the air do not count as bombers");
        for (Carrier carrier : carriers) {
            for (String id : new String[] {lb, tr}) {
                ShipAPI bomber = fighterAt(0f, 0f);
                carrier.wing(id).attacking.add(bomber);
                inPlay.add(bomber);
            }
        }
        group.advance(1f, none);
        check(first.pullBack == 0f, "no recall while the bombers are attacking");
        for (Carrier carrier : new Carrier[] {first, second}) {
            carrier.wing(lb).dropPayload();
            carrier.wing(tr).dropPayload();
        }
        group.advance(1f, none);
        check(first.pullBack == 0f, "no recall while one transport's bombers are still attacking");
        third.wing(lb).dropPayload();
        third.wing(tr).dropPayload();
        for (Carrier carrier : new Carrier[] {second, third}) {
            for (String id : new String[] {lb, tr}) carrier.wing(id).returning.get(0).fighter.getLocation().set(carrier.location);
        }
        group.advance(1f, none);
        check(first.pullBack > 0f && second.pullBack > 0f && third.pullBack > 0f,
                "once every bomber has dropped, vanilla pull-back recalls the whole group, escorts included");
        check(retreatOrders.isEmpty(), "the retreat starts on the next frame");
        group.advance(1f, none);
        check(retreatOrders.contains(second.api) && retreatOrders.contains(third.api)
                        && !retreatOrders.contains(first.api),
                "transports with their fighters home get a vanilla retreat order; the other waits for its own");
        check(!second.anchored() && second.topSpeed() == 100f && first.anchored(),
                "a retreating transport is released to fly; the other stays put");
        ShipAPI secondBomber = second.wing(lb).returning.get(0).fighter;
        offTheMap.accept(second);
        group.advance(1f, none);
        check(!inPlay.contains(secondBomber) && !removed[0], "off the map, it takes its fighters with it");
        group.advance(HefStrikeWings.RETURN_TIMEOUT, none);
        check(retreatOrders.contains(first.api),
                "stragglers or not, the last one retreats RETURN_TIMEOUT after the recall");
        offTheMap.accept(first);
        offTheMap.accept(third);
        group.advance(1f, none);
        check(removed[0] && !inPlay.contains(escort),
                "once the last transport is off the map the group is gone, fighters and all");

        // Farther from the launch point, fewer Rapid Dragons.
        carriers.clear();
        variantWings.clear();
        removed[0] = false;
        HefBattleReinforcements.StrikePlan far =
                new HefBattleReinforcements.StrikePlan("Task Force Peregrinus", HefBattleReinforcements.STRIKE_RANGE);
        check(far.dragons == 1, "at the edge of range the strike group is one Rapid Dragon");
        HefStrikeWings lone = new HefStrikeWings(far);
        lone.init(engine);
        lone.advance(far.firstWaveAt + 3f * gap + 0.5f, none);
        check(carriers.size() == 1 && java.util.Arrays.equals(variantWings.get(0), fullDeck),
                "and only that one deploys, with the full six wings");
        offTheMap.accept(carriers.get(0));

        // The enemy is beaten while the group is deploying: it retreats at once.
        carriers.clear();
        retreatOrders.clear();
        removed[0] = false;
        HefStrikeWings secondGroup = new HefStrikeWings(plan);
        secondGroup.init(engine);
        secondGroup.advance(plan.firstWaveAt + 0.5f, none);
        check(carriers.size() == 1, "a second battle sends its own group");
        ships.remove(enemy);
        inPlay.remove(enemy);
        secondGroup.advance(0.5f, none);
        check(retreatOrders.contains(carriers.get(0).api) && !carriers.get(0).anchored(),
                "with the enemy gone the deployed transport retreats");
        offTheMap.accept(carriers.get(0));
        secondGroup.advance(2f * gap, none);
        check(removed[0] && carriers.size() == 1, "and the others never deploy");
        HefStrikeWings thirdGroup = new HefStrikeWings(plan);
        thirdGroup.init(engine);
        carriers.clear();
        removed[0] = false;
        thirdGroup.advance(plan.firstWaveAt + 0.5f, none);
        check(carriers.isEmpty() && removed[0], "no strike group for a fight that is already over");

        // Transports can be destroyed; the group ends when none is left.
        ships.add(enemy);
        inPlay.add(enemy);
        carriers.clear();
        retreatOrders.clear();
        removed[0] = false;
        HefStrikeWings fourthGroup = new HefStrikeWings(plan);
        fourthGroup.init(engine);
        fourthGroup.advance(plan.firstWaveAt + 2f * gap + 0.5f, none);
        check(carriers.size() == 3, "all three transports deploy");
        ShipAPI orphan = fighterAt(0f, 0f);
        carriers.get(0).wing(bs).attacking.add(orphan);
        inPlay.add(orphan);
        for (Carrier carrier : carriers) {
            carrier.alive = false;
            carrier.hulk = true;
        }
        fourthGroup.advance(0.5f, none);
        check(removed[0] && retreatOrders.isEmpty() && inPlay.contains(orphan),
                "when the transports are destroyed the group is over; their fighters are left to vanilla");

        // The test mission adds the same group.
        carriers.clear();
        variantWings.clear();
        messages.clear();
        removed[0] = false;
        com.fs.starfarer.api.combat.EveryFrameCombatPlugin mission =
                HefStrikeWings.forMission("Task Force Peregrinus", 9, 45f);
        mission.init(engine);
        mission.advance(44f, none);
        check(carriers.isEmpty(), "the mission's group waits for its strike time");
        mission.advance(2f * gap + 1.5f, none);
        boolean missionDecks = variantWings.size() == 3;
        for (String[] wings : variantWings) missionDecks &= java.util.Arrays.equals(wings, fullDeck);
        check(carriers.size() == 3 && missionDecks && messages.get(0).contains("Task Force Peregrinus")
                        && carriers.get(2).wingRange.computeEffective(4000f) >= 4000f + mapHeight,
                "the mission's three Rapid Dragons deploy at 45 s with six wings each and the long fighter range");
        variantWings.clear();
        carriers.clear();
        com.fs.starfarer.api.combat.EveryFrameCombatPlugin small =
                HefStrikeWings.forMission("Task Force Peregrinus", 0, 1f);
        small.init(engine);
        small.advance(1.5f, none);
        small.advance(3f * gap, none);
        check(carriers.size() == 1 && java.util.Arrays.equals(variantWings.get(0), fullDeck),
                "forMission keeps the Rapid Dragon count between 1 and 3");

        // Data: the hull has the six bays the group fills, and the mission asks for three.
        String hull = null;
        for (String line : Files.readAllLines(Paths.get("data/hulls/ship_data.csv"), StandardCharsets.UTF_8)) {
            if (line.startsWith("Rapid Dragon,chief_navigator_rapid_dragon,")) hull = line;
        }
        check(hull != null && hull.split(",")[12].equals(String.valueOf(bays)),
                "the Rapid Dragon hull has six fighter bays in ship_data.csv");
        String missionSource = new String(Files.readAllBytes(Paths.get(
                "data/missions/chief_navigator_strike_wing_test/MissionDefinition.java")), StandardCharsets.UTF_8);
        check(missionSource.contains("static final int DRAGONS = 3;")
                        && missionSource.contains("\"Task Force Peregrinus\", DRAGONS, FIRST_WAVE_AT"),
                "the Strike Wing Reinforcement Test mission sends three Rapid Dragons");
    }

    /** A sector for the jump-in and sensor checks: the HEF faction, memory and the player fleet. */
    static final class JumpWorld {
        final Memory memory = new Memory();
        final List<com.fs.starfarer.api.campaign.PlanetAPI> planets = new ArrayList<>();
        final List<SectorEntityToken> jumpPoints = new ArrayList<>();
        final Vector2f playerLocation = new Vector2f(0f, 0f);
        final List<FleetMemberAPI> members = new ArrayList<>();
        boolean hyperspace;
        final Memory systemMemory = new Memory();
        final Memory cambra = new Memory();
        final SectorEntityToken station = mock(SectorEntityToken.class, (name, a) ->
                name.equals("getMemoryWithoutUpdate") ? cambra.api : null);
        final StarSystemAPI pagasae = mock(StarSystemAPI.class, (name, a) -> {
            if (name.equals("getOptionalUniqueId")) return OdysseyExpanseSystem.PAGASAE_ID;
            if (name.equals("getMemoryWithoutUpdate")) return systemMemory.api;
            if (name.equals("getEntityById") && HefSiteDefense.CAMBRA_ID.equals(a[0])) return station;
            return null;
        });
        boolean hefHostile = true;
        final LocationAPI here = mock(LocationAPI.class, (name, a) -> {
            if (name.equals("getPlanets")) return planets;
            if (name.equals("getJumpPoints")) return jumpPoints;
            return null;
        });
        final FleetDataAPI data = mock(FleetDataAPI.class, (name, a) ->
                name.equals("getMembersListCopy") ? new ArrayList<>(members) : null);
        final CampaignFleetAPI player = mock(CampaignFleetAPI.class, (name, a) -> {
            if (name.equals("getContainingLocation")) return here;
            if (name.equals("getLocation")) return playerLocation;
            if (name.equals("getRadius")) return 50f;
            if (name.equals("getFleetData")) return data;
            if (name.equals("isInHyperspace")) return hyperspace;
            if (name.equals("getCargo")) throw new AssertionError("Sensor consulted fleet cargo");
            if (name.equals("isPlayerFleet")) return true;
            return null;
        });
        final FactionAPI hef = mock(FactionAPI.class, (name, a) -> {
            if (name.equals("getId")) return HegemonyExpeditionFaction.ID;
            if (name.equals("isHostileTo")) return hefHostile;
            return null;
        });
        final SectorAPI api = mock(SectorAPI.class, (name, a) -> {
            if (name.equals("getMemoryWithoutUpdate")) return memory.api;
            if (name.equals("getPlayerFleet")) return player;
            if (name.equals("getStarSystems")) return List.of(pagasae);
            if (name.equals("getFaction")) return HegemonyExpeditionFaction.ID.equals(a[0]) ? hef : null;
            return null;
        });

        JumpWorld install() {
            systemMemory.api.set(HefCommsRegression.authoredMarker(), true);
            Global.setSector(api);
            return this;
        }

        void fleetDP(float dp) {
            members.clear();
            members.add(mock(FleetMemberAPI.class, (name, a) ->
                    name.equals("getDeploymentPointsCost") ? dp : null));
        }

        SectorEntityToken body(Class<? extends SectorEntityToken> type, float x, float radius) {
            Vector2f location = new Vector2f(x, 0f);
            return mock(type, (name, a) -> {
                if (name.equals("getLocation")) return location;
                if (name.equals("getRadius")) return radius;
                return null;
            });
        }

        /** A battle with an HEF fleet on the enemy side. */
        BattleAPI hefBattle() {
            Memory fleetMemory = new Memory();
            CampaignFleetAPI hefFleet = mock(CampaignFleetAPI.class, (name, a) -> name.equals("getFaction") ? hef
                    : name.equals("getMemoryWithoutUpdate") ? fleetMemory.api : null);
            List<CampaignFleetAPI> side = new ArrayList<>();
            side.add(hefFleet);
            return mock(BattleAPI.class, (name, a) -> name.equals("getNonPlayerSide") ? side : null);
        }
    }

    static void transverseShips() {
        var random = new java.util.Random(195);
        Set<String> variants = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            if (!PeregriniFleets.LEGION.equals(PeregriniFleets.flagshipVariant(true, random))) {
                throw new AssertionError("A Cambra jump lost its Legion");
            }
            variants.add(PeregriniFleets.flagshipVariant(false, random));
        }
        check(variants.equals(Set.of(PeregriniFleets.EAGLE, PeregriniFleets.FALCON, PeregriniFleets.LEGION)),
                "Every transverse wave has a Peregrini flagship");
        var legion = mock(FleetMemberAPI.class, (n, a) -> n.equals("getDeploymentPointsCost") ? 40f : null);
        var cruiser = mock(FleetMemberAPI.class, (n, a) -> n.equals("getDeploymentPointsCost") ? 20f : null);
        var escort = mock(FleetMemberAPI.class, (n, a) -> n.equals("getDeploymentPointsCost") ? 9f : null);
        var ships = new ArrayList<>(List.of(cruiser, escort, legion));
        var data = mock(FleetDataAPI.class, (n, a) -> switch(n) {
            case "getMembersListCopy" -> new ArrayList<>(ships);
            case "removeFleetMember" -> ships.remove(a[0]);
            default -> null;
        });
        var fleet = mock(CampaignFleetAPI.class, (n, a) -> switch(n) {
            case "getFlagship" -> legion;
            case "getFleetData" -> data;
            default -> null;
        });
        PeregriniFleets.trimToDP(fleet, PeregriniTransverseJump.scaledDP(1f));
        check(ships.equals(List.of(escort, legion)) && PeregriniFleets.getDeploymentPoints(fleet) == 49f,
                "Cambra's Legion and a fitting escort survive the smallest jump budget");
    }

    static void transverseOdds() {
        JumpWorld world = new JumpWorld().install();
        world.fleetDP(50f);
        PeregriniTransverseJump.Odds odds = PeregriniTransverseJump.odds(world.player, 7);
        check(!odds.isPossible() && odds.reason.contains("no planet"),
                "in open space, away from any planet, star or jump point, no transverse jump can come");
        world.planets.add((com.fs.starfarer.api.campaign.PlanetAPI) world.body(
                com.fs.starfarer.api.campaign.PlanetAPI.class, 2300f, 200f));
        check(!PeregriniTransverseJump.odds(world.player, 7).isPossible(),
                "a planet 2,050 units away, edge to edge, is too far");
        world.planets.clear();
        world.planets.add((com.fs.starfarer.api.campaign.PlanetAPI) world.body(
                com.fs.starfarer.api.campaign.PlanetAPI.class, 2250f, 200f));
        check(PeregriniTransverseJump.nearJumpAnchor(world.player),
                "a planet or star exactly 2,000 units away, edge to edge, anchors a jump");
        world.planets.clear();
        world.jumpPoints.add(world.body(SectorEntityToken.class, 1000f, 100f));
        check(PeregriniTransverseJump.nearJumpAnchor(world.player), "so does a jump point");
        check(PeregriniTransverseJump.ANCHOR_RADIUS == 2000f, "the anchor radius is 2,000 units");

        odds = PeregriniTransverseJump.odds(world.player, PeregriniTransverseJump.DEBUT_FIGHT - 1);
        check(!odds.isPossible(), "before the debut fight there is no jump-in");
        odds = PeregriniTransverseJump.odds(world.player, PeregriniTransverseJump.DEBUT_FIGHT);
        check(odds.isPossible() && odds.debut && odds.chance == 1f, "the debut fight near a body is certain");
        world.jumpPoints.clear();
        odds = PeregriniTransverseJump.odds(world.player, PeregriniTransverseJump.DEBUT_FIGHT + 2);
        check(!odds.isPossible() && !odds.debut, "a debut fight in open space waits for a later fight");
        world.jumpPoints.add(world.body(SectorEntityToken.class, 1000f, 100f));
        world.memory.values.put(PeregriniTransverseJump.DEBUT_JUMPED, true);
        odds = PeregriniTransverseJump.odds(world.player, 9);
        check(!odds.debut && odds.chance == 0.33f, "after the debut, at 50 DP: 33%");
        for (float dp : new float[] {10f, 140f, 240f, 500f}) {
            world.fleetDP(dp);
            odds = PeregriniTransverseJump.odds(world.player, 9);
            check(odds.chance == 0.33f && PeregriniTransverseJump.scaledDP(odds.fleetDP)
                    == Math.min(240f, Math.max(50f, dp)), "only the force scales at " + dp + " DP");
        }

        world.memory.values.put(PeregriniTransverseJump.HOSTILE_FIGHTS, 4);
        BattleAPI battle = world.hefBattle();
        PeregriniTransverseJump.Odds upcoming = PeregriniTransverseJump.upcoming(battle, world.player);
        check(upcoming != null && upcoming.chance == 0.33f,
                "the pre-battle odds are the ones the roll will use");
        world.hefHostile = false;
        upcoming = PeregriniTransverseJump.upcoming(battle, world.player);
        check(upcoming != null && !upcoming.isPossible(), "no jump-in while the HEF is not hostile");
        world.hefHostile = true;
        BattleAPI other = mock(BattleAPI.class, (name, a) ->
                name.equals("getNonPlayerSide") ? new ArrayList<CampaignFleetAPI>() : null);
        check(PeregriniTransverseJump.upcoming(other, world.player) == null && PeregriniTransverseJump.upcoming(null, world.player) == null,
                "a fight with no HEF or TFP fleet gets no reading");
    }

    static void transverseDetector() {
        JumpWorld world = new JumpWorld().install();
        world.fleetDP(50f);
        world.jumpPoints.add(world.body(SectorEntityToken.class, 1000f, 100f));
        world.memory.values.put(PeregriniTransverseJump.DEBUT_JUMPED, true);
        Global.setSettings(mock(SettingsAPI.class, (name, a) -> name.equals("getColor") ? Color.WHITE : null));

        check(!com.fs.starfarer.api.campaign.listeners.ShowLootListener.class.isAssignableFrom(TransverseDetector.class),
                "the sensor no longer rolls on loot");
        check(TransverseDetector.level() == 0, "no war event");
        HefWarIntel war = HefWarIntel.ensure(null);
        check(TransverseDetector.level() == 0, "peaceful briefing");
        world.memory.api.set(HegemonyExpeditionQuest.STARTED, true);
        check(TransverseDetector.formatPercent(0.33f).equals("33%") && TransverseDetector.formatPercent(1f).equals("100%")
                        && TransverseDetector.formatPercent(0f).equals("0%") && TransverseDetector.formatPercent(0.1f).equals("10%"),
                "the exact chance reads 33%, 100%, 0%, 10%");

        List<String> lines = new ArrayList<>();
        List<String> highlights = new ArrayList<>();
        TextPanelAPI text = mock(TextPanelAPI.class, (name, a) -> {
            if (name.equals("addPara")) {
                lines.add((String) a[0]);
                Object last = a[a.length - 1];
                if (last instanceof String[]) highlights.addAll(java.util.Arrays.asList((String[]) last));
            }
            return null;
        });
        InteractionDialogAPI dialog = mock(InteractionDialogAPI.class, (name, a) -> name.equals("getTextPanel") ? text : null);
        BattleAPI battle = world.hefBattle();
        FactionAPI tfp = mock(FactionAPI.class, (n, a) -> n.equals("getId") ? PeregriniFleets.TEMPLATE_FACTION : null);
        boolean[] fighters = {false};
        FleetMemberAPI member = mock(FleetMemberAPI.class, (n, a) -> switch (n) {
            case "getId" -> "escort";
            case "isFighterWing" -> fighters[0];
            default -> null;
        });
        FleetDataAPI data = mock(FleetDataAPI.class, (n, a) -> n.equals("getMembersListCopy") ? List.of(member) : null);
        Memory patrol = new Memory();
        CampaignFleetAPI fleet = mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
            case "getFaction" -> tfp;
            case "getMemoryWithoutUpdate" -> patrol.api;
            case "getFleetData" -> data;
            default -> null;
        });
        BattleAPI ambush = mock(BattleAPI.class, (n, a) -> n.equals("getNonPlayerSide") ? List.of(fleet) : null);

        war.setProgress(24);
        TransverseDetector.report(dialog, ambush);
        check(lines.isEmpty() && TransverseDetector.level() == 0, "no readings at 24");
        war.setProgress(25);
        TransverseDetector.report(dialog, battle);
        check(lines.size() == 2 && highlights.equals(List.of("possible", "not possible")),
                "25 opens both warnings, pure HEF can jump but cannot rig asteroids");
        lines.clear();
        highlights.clear();
        world.memory.api.set(HegemonyExpeditionQuest.TFP_DEFEATED, true);
        world.memory.api.set(HefAviFleet.CODES, true);
        war.setProgress(74);
        TransverseDetector.report(dialog, ambush);
        check(lines.size() == 2 && highlights.equals(List.of("possible", "possible")),
                "74 still shows only warnings, Peregrinus can do both");
        lines.clear();
        highlights.clear();
        war.setProgress(75);
        TransverseDetector.report(dialog, ambush);
        check(lines.size() == 2 && highlights.equals(List.of("33%", "possible", "3", "650-1100")),
                "75 opens the exact jump chance and launcher count and range");
        lines.clear();
        highlights.clear();
        check(HefSiteDefense.findCambra() == world.station, "battle uses the Pagasae station");
        world.cambra.api.set(HefSiteDefense.DEFEATED, true);
        TransverseDetector.report(dialog, ambush);
        check(highlights.equals(List.of("0%", "possible", "3", "650-1100")),
                "Cambra offline stops jumps, not asteroid traps");
        lines.clear();
        highlights.clear();
        world.cambra.api.unset(HefSiteDefense.DEFEATED);
        world.jumpPoints.clear();
        world.hyperspace = true;
        TransverseDetector.report(dialog, ambush);
        check(highlights.equals(List.of("0%", "not possible")), "hyperspace has no combat asteroids");
        world.hyperspace = false;
        fighters[0] = true;
        check(!PeregriniAsteroidAmbush.possible(ambush, world.player), "a fighter wing cannot set traps");
        fighters[0] = false;
        lines.clear();
        BattleAPI other = mock(BattleAPI.class, (name, a) ->
                name.equals("getNonPlayerSide") ? new ArrayList<CampaignFleetAPI>() : null);
        TransverseDetector.report(dialog, other);
        check(lines.isEmpty(), "unrelated fight gets no readings");
        war.setProgress(100);
        check(TransverseDetector.level() == 2, "readings work during the finale");
        world.memory.api.set(HegemonyExpeditionQuest.STOOD_DOWN, true);
        check(TransverseDetector.level() == 0, "stand-down ends the readings");
        world.memory.api.unset(HegemonyExpeditionQuest.STOOD_DOWN);
        world.memory.api.set(HegemonyExpeditionQuest.DONE, true);
        TransverseDetector.report(dialog, ambush);
        check(lines.isEmpty(), "a completed event is silent");
    }

    static void qShips() throws Exception {
        String tag = HefQShipRouteManager.DECOY_TAG;
        List<String> plain = new ArrayList<>();
        plain.add("other");
        List<String> tagged = new ArrayList<>(plain);
        tagged.add(tag + "chief_navigator_eagle_peregrini_Elite");
        check(HefQShipRouteManager.warshipFor(mock(ShipVariantAPI.class, (n, a) -> n.equals("getTags") ? tagged : null))
                        .equals("chief_navigator_eagle_peregrini_Elite")
                        && HefQShipRouteManager.warshipFor(mock(ShipVariantAPI.class, (n, a) -> n.equals("getTags") ? plain : null)) == null
                        && HefQShipRouteManager.warshipFor(null) == null,
                "a decoy's tag names the warship it hides");

        // Disguise: freighters largest first, cruisers alternate Eagle and Falcon, smaller ones an Enforcer.
        List<FleetMemberAPI> members = new ArrayList<>();
        Map<FleetMemberAPI, List<String>> addedTags = new HashMap<>();
        List<String> originalTags = new ArrayList<>();
        java.util.function.BiFunction<ShipAPI.HullSize, Boolean, FleetMemberAPI> member = (size, freighter) -> {
            ShipHullSpecAPI spec = mock(ShipHullSpecAPI.class, (n, a) -> {
                if (n.equals("getBaseHullId")) return size == ShipAPI.HullSize.CAPITAL_SHIP ? "atlas" : "buffalo";
                if (n.equals("getHullSize")) return size;
                if (n.equals("getHints")) {
                    java.util.EnumSet<ShipHullSpecAPI.ShipTypeHints> hints =
                            java.util.EnumSet.noneOf(ShipHullSpecAPI.ShipTypeHints.class);
                    if (freighter) hints.add(ShipHullSpecAPI.ShipTypeHints.FREIGHTER);
                    return hints;
                }
                return null;
            });
            List<String> tags = new ArrayList<>();
            ShipVariantAPI copy = mock(ShipVariantAPI.class, (n, a) -> {
                if (n.equals("addTag")) tags.add((String) a[0]);
                return null;
            });
            ShipVariantAPI original = mock(ShipVariantAPI.class, (n, a) -> {
                if (n.equals("clone")) return copy;
                if (n.equals("addTag")) originalTags.add((String) a[0]);
                return null;
            });
            ShipVariantAPI[] current = {original};
            FleetMemberAPI m = mock(FleetMemberAPI.class, (n, a) -> {
                if (n.equals("getHullSpec")) return spec;
                if (n.equals("getRepairTracker")) return mock(RepairTrackerAPI.class, (name, args) -> null);
                if (n.equals("getVariant")) return current[0];
                if (n.equals("setVariant")) current[0] = (ShipVariantAPI) a[0];
                return null;
            });
            addedTags.put(m, tags);
            members.add(m);
            return m;
        };
        FleetMemberAPI escort = member.apply(ShipAPI.HullSize.FRIGATE, false);
        FleetMemberAPI smallFreighter = member.apply(ShipAPI.HullSize.DESTROYER, true);
        FleetMemberAPI bigA = member.apply(ShipAPI.HullSize.CRUISER, true);
        FleetMemberAPI bigB = member.apply(ShipAPI.HullSize.CRUISER, true);
        FleetDataAPI data = mock(FleetDataAPI.class, (n, a) -> n.equals("getMembersListCopy") ? new ArrayList<>(members) : null);
        CampaignFleetAPI convoy = mock(CampaignFleetAPI.class, (n, a) -> n.equals("getFleetData") ? data : null);
        int disguised = HefQShipRouteManager.disguise(convoy);
        check(disguised == 3 && addedTags.get(escort).isEmpty(), "every freighter is disguised; the escort is not");
        check(addedTags.get(bigA).equals(java.util.Collections.singletonList(tag + HefQShipRouteManager.CRUISER_A))
                        && addedTags.get(bigB).equals(java.util.Collections.singletonList(tag + HefQShipRouteManager.CRUISER_B))
                        && addedTags.get(smallFreighter).equals(java.util.Collections.singletonList(tag + HefQShipRouteManager.SMALL)),
                "cruiser freighters hide an Eagle and a Falcon, the smaller one an Enforcer");
        check(originalTags.isEmpty() && bigA.getVariant() != null,
                "each decoy gets its own copy of its variant; the shared variant is untouched");
        members.clear();
        for (int i = 0; i < 6; i++) member.apply(ShipAPI.HullSize.DESTROYER, true);
        check(HefQShipRouteManager.disguise(convoy) == HefQShipRouteManager.MAX_DECOYS,
                "at most four freighters are disguised");

        RouteData atlasRun = new RouteData(HefQShipRouteManager.ROUTE_SOURCE, null, 123L, null);
        RouteData second = new RouteData(HefQShipRouteManager.ROUTE_SOURCE, null, 234L, null);
        RouteData regular = new RouteData(HefHaulerRouteManager.ROUTE_SOURCE, null, 345L, null);
        HefQShipRouteManager.assignAtlasRun(atlasRun, List.of(atlasRun));
        HefQShipRouteManager.assignAtlasRun(second, List.of(atlasRun, second));
        check("atlas_Standard".equals(atlasRun.getCustom()) && second.getCustom() == null,
                "one dedicated Atlas route alongside ordinary Q-ships");
        for (int i = 0; i < 5; i++) {
            members.clear();
            for (int j = 0; j < 5; j++) member.apply(ShipAPI.HullSize.DESTROYER, true);
            boolean rolledAtlas = i == 1 || i == 3;
            if (rolledAtlas) member.apply(ShipAPI.HullSize.CAPITAL_SHIP, true);
            RouteData route = i < 2 ? regular : i < 4 ? atlasRun : second;
            Memory memory = new Memory();
            FleetDataAPI cargo = mock(FleetDataAPI.class, (n, a) -> {
                if (n.equals("getMembersListCopy")) return new ArrayList<>(members);
                if (n.equals("addFleetMember") && "atlas_Standard".equals(a[0]))
                    return member.apply(ShipAPI.HullSize.CAPITAL_SHIP, true);
                return null;
            });
            CampaignFleetAPI run = mock(CampaignFleetAPI.class, (n, a) -> switch(n) {
                case "getFleetData" -> cargo;
                case "getMemoryWithoutUpdate" -> memory.api;
                default -> null;
            });
            check(HefQShipRouteManager.prepareHauler(run, route)
                    && HefQShipRouteManager.isConvoy(run) == (i != 0)
                    && memory.api.getBoolean(MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY) == (i != 0),
                    "Q-ship routing and recovery for hauler case " + i);
            boolean hasAtlas = rolledAtlas || route == atlasRun;
            check(members.size() == (hasAtlas ? 6 : 5)
                    && (!hasAtlas || addedTags.get(members.get(5)).equals(List.of(tag + HefQShipRouteManager.CRUISER_A))),
                    "Atlas is present once and gets a disguise before smaller freighters, case " + i);
        }
        HefQShipRouteManager.assignAtlasRun(second, List.of(second));
        check("atlas_Standard".equals(second.getCustom()), "replacement Atlas run after the previous one leaves");

        Memory convoyMemory = new Memory();
        convoyMemory.values.put(HefQShipRouteManager.MARKER, true);
        CampaignFleetAPI marked = mock(CampaignFleetAPI.class, (n, a) -> n.equals("getMemoryWithoutUpdate") ? convoyMemory.api : null);
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (n, a) -> {
            if (n.equals("getMemoryWithoutUpdate")) return convoyMemory.api;
            if (n.equals("isPlayerFleet")) return true;
            return null;
        });
        List<CampaignFleetAPI> side = new ArrayList<>();
        BattleAPI battle = mock(BattleAPI.class, (n, a) -> n.equals("getNonPlayerSide") ? side : null);
        check(HefQShipRouteManager.isConvoy(marked) && !HefQShipRouteManager.isConvoy(player)
                        && !HefQShipRouteManager.hasConvoy(battle),
                "a marked fleet is a Q-ship convoy; the player's fleet never is");
        side.add(marked);
        check(HefQShipRouteManager.hasConvoy(battle), "a battle with a convoy on the enemy side has one");

        // Combat: the reveal plugin is added only for such a battle.
        List<Object> plugins = new ArrayList<>();
        CombatEngineAPI addOnly = mock(CombatEngineAPI.class, (n, a) -> {
            if (n.equals("addPlugin")) plugins.add(a[0]);
            return null;
        });
        QShipReveal.addIfNeeded(addOnly, battle);
        side.clear();
        QShipReveal.addIfNeeded(addOnly, battle);
        check(plugins.size() == 1 && plugins.get(0) instanceof QShipReveal, "the reveal runs only in a battle against a convoy");

        // Combat: a damaged decoy blows apart for real and its warship comes out.
        Global.setSettings(mock(SettingsAPI.class, (n, a) -> n.equals("getColor") ? Color.WHITE : null));
        RepairTrackerAPI tracker = mock(RepairTrackerAPI.class, (n, a) -> n.equals("getMaxCR") ? 0.7f : null);
        List<String> builtVariants = new ArrayList<>();
        List<String> shipNames = new ArrayList<>();
        Global.setFactory(mock(FactoryAPI.class, (n, a) -> {
            if (!n.equals("createFleetMember")) return null;
            builtVariants.add((String) a[1]);
            return mock(FleetMemberAPI.class, (m, b) -> {
                if (m.equals("getRepairTracker")) return tracker;
                if (m.equals("setShipName")) shipNames.add((String) b[0]);
                return null;
            });
        }));
        float[] hull = {1f};
        Vector2f decoyLocation = new Vector2f(100f, 200f);
        ShipVariantAPI decoyVariant = mock(ShipVariantAPI.class, (n, a) -> n.equals("getTags") ? tagged : null);
        ShipAPI decoy = mock(ShipAPI.class, (n, a) -> {
            if (n.equals("getOwner")) return 1;
            if (n.equals("isAlive")) return true;
            if (n.equals("getVariant")) return decoyVariant;
            if (n.equals("getHullLevel")) return hull[0];
            if (n.equals("getLocation")) return decoyLocation;
            if (n.equals("getVelocity")) return new Vector2f();
            if (n.equals("getName")) return "HSS Ballast";
            if (n.equals("getCollisionRadius")) return 100f;
            if (n.equals("getMaxHitpoints")) return 5000f;
            return null;
        });
        ShipHullSpecAPI warshipSpec = mock(ShipHullSpecAPI.class, (n, a) -> n.equals("getHullName") ? "Eagle" : null);
        Vector2f warshipVelocity = new Vector2f();
        ShipAPI warship = mock(ShipAPI.class, (n, a) -> {
            if (n.equals("getVelocity")) return warshipVelocity;
            if (n.equals("getHullSpec")) return warshipSpec;
            return null;
        });
        List<Object> killed = new ArrayList<>();
        List<Object> spawned = new ArrayList<>();
        Set<Object> inPlay = new HashSet<>();
        inPlay.add(decoy);
        List<ShipAPI> ships = new ArrayList<>();
        ships.add(decoy);
        List<String> messages = new ArrayList<>();
        CombatFleetManagerAPI manager = mock(CombatFleetManagerAPI.class, (n, a) -> {
            if (n.equals("getOwner")) return 1;
            if (n.equals("spawnFleetMember")) {
                spawned.add(a[0]);
                return warship;
            }
            return null;
        });
        CombatUIAPI ui = mock(CombatUIAPI.class, (n, a) -> {
            if (n.equals("addMessage")) messages.add(String.valueOf(java.util.Arrays.asList((Object[]) a[1])));
            return null;
        });
        CombatEngineAPI engine = mock(CombatEngineAPI.class, (n, a) -> {
            if (n.equals("getShips")) return new ArrayList<>(ships);
            if (n.equals("getFleetManager")) return FleetSide.ENEMY.equals(a[0]) ? manager : null;
            if (n.equals("getCombatUI")) return ui;
            if (n.equals("isEntityInPlay")) return inPlay.contains(a[0]);
            if (n.equals("removeEntity")) inPlay.remove(a[0]);
            if (n.equals("applyDamage") && a[0] == decoy) killed.add(a[2]);
            return null;
        });
        QShipReveal reveal = new QShipReveal();
        reveal.init(engine);
        List<com.fs.starfarer.api.input.InputEventAPI> none = new ArrayList<>();
        reveal.advance(0.1f, none);
        check(killed.isEmpty(), "an undamaged decoy with no one near keeps its disguise");
        hull[0] = 0.9f;
        reveal.advance(0.1f, none);
        check(killed.size() == 1 && (Float) killed.get(0) > 5000f && spawned.isEmpty(),
                "once damaged it is destroyed for real, so vanilla records the freighter lost");
        reveal.advance(QShipReveal.EMERGE_DELAY, none);
        check(spawned.size() == 1 && builtVariants.equals(java.util.Collections.singletonList("chief_navigator_eagle_peregrini_Elite"))
                        && shipNames.contains("HSS Ballast") && !inPlay.contains(decoy),
                "then its hulk is cleared and the warship it hid comes out under the same name");
        check(messages.size() == 1 && messages.get(0).contains("was a Q-ship"), "with the Q-ship message");
        reveal.advance(1f, none);
        check(killed.size() == 1 && spawned.size() == 1, "each decoy springs once");

        // The fleet dialog: the convoy flees like a hauler until the battle starts, then fights.
        com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.FIDConfig config =
                QShipInteractionDialog.createConfig();
        com.fs.starfarer.api.combat.BattleCreationContext bcc =
                new com.fs.starfarer.api.combat.BattleCreationContext(null, null, null, null);
        config.delegate.battleContextCreated(null, bcc);
        check(!config.alwaysAttackVsAttack,
                "the convoy can still try to disengage, so vanilla offers the second-in-command order");
        check(bcc.enemyDeployAll, "in battle the convoy deploys everything, decoys included");
        check(QShipInteractionDialog.convoyGoal(com.fs.starfarer.api.fleet.FleetGoal.ESCAPE)
                        == com.fs.starfarer.api.fleet.FleetGoal.ATTACK
                        && QShipInteractionDialog.convoyGoal(com.fs.starfarer.api.fleet.FleetGoal.ATTACK)
                        == com.fs.starfarer.api.fleet.FleetGoal.ATTACK,
                "once the battle starts a fleeing convoy turns and fights");

        qPursuit();
        String rules = new String(Files.readAllBytes(Paths.get("data/campaign/rules.csv")), StandardCharsets.UTF_8);
        int at = rules.indexOf("\nchiefNavigatorQShipSecondInCommand," + QShipInteractionDialog.SECOND_IN_COMMAND_TRIGGER + ",");
        check(at >= 0 && !rules.contains("chiefNavigatorQShipTakeCommand:"),
                "the ambush report no longer forces a manual battle");
        String items = new String(Files.readAllBytes(Paths.get("data/campaign/special_items.csv")), StandardCharsets.UTF_8);
        check(items.contains("\nTransverse Wake Sensor," + TransverseDetector.ITEM_ID + ",\"no_drop, no_drop_salvage, no_sell\""),
                "special_items.csv has the Transverse Wake Sensor, kept out of vanilla's random drops");
    }

    static void qPursuit() {
        int convoys = 0;
        for (int i = 0; i < 8; i++) {
            String id = "chief_navigator_hef_requisition_test_" + i;
            Memory memory = new Memory();
            memory.values.put(HefRequisitionCrews.BEG, i >= 4);
            final Set<String> tags = new HashSet<>();
            ShipVariantAPI[] variant = new ShipVariantAPI[1];
            variant[0] = mock(ShipVariantAPI.class, (n, a) -> {
                if (n.equals("clone")) return variant[0];
                if (n.equals("getTags")) return tags;
                if (n.equals("addTag")) tags.add((String) a[0]);
                return null;
            });
            ShipHullSpecAPI spec = mock(ShipHullSpecAPI.class, (n, a) -> switch (n) {
                case "getHints" -> java.util.EnumSet.noneOf(ShipHullSpecAPI.ShipTypeHints.class);
                case "getHullSize" -> ShipAPI.HullSize.FRIGATE;
                default -> null;
            });
            FleetMemberAPI rig = mock(FleetMemberAPI.class, (n, a) -> switch (n) {
                case "getHullSpec" -> spec;
                case "getVariant" -> variant[0];
                case "isCivilian" -> true;
                default -> null;
            });
            FleetDataAPI data = mock(FleetDataAPI.class, (n, a) -> n.equals("getMembersListCopy") ? List.of(rig) : null);
            CampaignFleetAPI crew = mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
                case "getId" -> id;
                case "getFleetData" -> data;
                case "getMemoryWithoutUpdate" -> memory.api;
                default -> null;
            });
            HefRequisitionCrews.prepareQShip(crew);
            HefRequisitionCrews.prepareQShip(crew);
            EngagementResultForFleetImpl result = new EngagementResultForFleetImpl(crew);
            result.getRetreated().add(rig);
            boolean disguised = HefQShipRouteManager.isConvoy(crew);
            check(QShipInteractionDialog.hasDecoy(result) == disguised, "only disguised crews spring the trap");
            if (disguised) {
                convoys++;
                check(i < 4 && tags.size() == 1, "beggars are excluded and the rig is tagged once");
                result.getRetreated().clear();
                result.getDisabled().add(rig);
                check(QShipInteractionDialog.hasDecoy(result), "a decoy disabled in pursuit still fires");
            }
        }
        check(convoys == 1, "one in four hostile crews, stable across reloads");
        for (int count : new int[] {0, 1, 4, 5}) {
            EngagementResultForFleetImpl pursuit = new EngagementResultForFleetImpl(null);
            FleetMemberAPI ally = mock(FleetMemberAPI.class, (n, a) -> n.equals("isAlly") ? true : null);
            FleetMemberAPI reserve = mock(FleetMemberAPI.class, (n, a) -> null);
            pursuit.getDeployed().add(ally);
            pursuit.getReserves().add(reserve);
            for (int i = 0; i < count; i++) {
                float[] hull = {1f};
                FleetMemberStatusAPI status = mock(FleetMemberStatusAPI.class, (n, a) -> {
                    if (n.equals("disable")) hull[0] = 0f;
                    if (n.equals("applyHullFractionDamage")) hull[0] -= (Float) a[0];
                    return n.equals("getHullFraction") ? hull[0] : null;
                });
                pursuit.getDeployed().add(mock(FleetMemberAPI.class, (n, a) -> n.equals("getStatus") ? status : null));
            }
            check(QShipInteractionDialog.ambushPursuers(pursuit) == (count > 0)
                    && pursuit.getDisabled().size() == (count + 1) / 2
                    && pursuit.getDeployed().size() == 1 + count / 2
                    && pursuit.getDeployed().contains(ally) && pursuit.getReserves().equals(List.of(reserve)),
                    "only selected pursuers take losses, group size " + count);
            for (FleetMemberAPI ship : pursuit.getDeployed()) {
                if (ship != ally) check(ship.getStatus().getHullFraction() == 0.65f, "survivor takes 35% hull damage");
            }
        }
    }
}
