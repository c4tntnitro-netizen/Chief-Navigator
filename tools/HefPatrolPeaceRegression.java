package chiefnavigator.quest;

import com.fs.starfarer.api.FactoryAPI;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.util.Misc;
import data.campaign.rulecmd.ChiefNavigatorHefHailCMD;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * December 17, 2026: a patrol that catches the player says something, and then either fights
 * or leaves them alone. One payment covers every patrol. Task Force Peregrinus inspects.
 */
public final class HefPatrolPeaceRegression {
    static int checks;
    static final MemoryAPI sector = new com.fs.starfarer.campaign.rules.Memory();
    static final List<CampaignFleetAPI> here = new ArrayList<>();
    static final List<FleetMemberAPI> ships = new ArrayList<>();
    static final Map<String, Float> lost = new LinkedHashMap<>();
    static final Set<CampaignFleetAPI> fighting = new HashSet<>();
    static boolean hostile, transponder = true, dialog;
    static RepLevel level = RepLevel.NEUTRAL;
    static float relation;

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    static <T> T mock(Class<T> type, HefBattleEventRegression.Call call) {
        return HefBattleEventRegression.mock(type, call);
    }

    static CampaignFleetAPI fleet(String patrolKey) {
        MemoryAPI memory = new com.fs.starfarer.campaign.rules.Memory();
        if (patrolKey != null) memory.set(OrionSeededPatrols.SEEDED_PATROL_MARKER, patrolKey);
        CampaignFleetAPI[] self = new CampaignFleetAPI[1];
        self[0] = mock(CampaignFleetAPI.class, (n, a) -> {
            switch (n) {
                case "getMemoryWithoutUpdate": return memory;
                case "getEffectiveStrength": return 100f;
                case "getFleetPoints": return 50;
                case "getBattle": return fighting.contains(self[0]) ? mock(BattleAPI.class, (m, b) -> null) : null;
            }
            return null;
        });
        return self[0];
    }

    /** As configureSeededHegemonyPatrol and HefRequisitionCrews.configure leave them. */
    static CampaignFleetAPI patrol(String key) {
        CampaignFleetAPI fleet = fleet(key);
        OdysseyStrandedFleetsScript.configureSeededHegemonyPatrol(fleet);
        here.add(fleet);
        return fleet;
    }

    static MemoryAPI memory(CampaignFleetAPI fleet) {
        return fleet.getMemoryWithoutUpdate();
    }

    /** The fleet AI's own test (TacticalModule.isHostileTo) for a fleet with these flags. */
    static boolean chases(CampaignFleetAPI fleet) {
        MemoryAPI memory = memory(fleet);
        if (memory.getBoolean(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE)
                && memory.getBoolean(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE)) return false;
        return memory.getBoolean(MemFlags.MEMORY_KEY_MAKE_HOSTILE);
    }

    static boolean canWalkAway(CampaignFleetAPI fleet) {
        return memory(fleet).getBoolean(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE);
    }

    static int passes;

    static void patrols() {
        for (String key : new String[] {"alpha_hegemony", "pagasae_hegemony", "pagasae_hegemony"}) {
            // The last pass is at a slightly poor standing, where payment used to buy nothing.
            relation = passes++ == 2 ? -0.2f : 0f;
            here.clear();
            sector.unset(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE);
            CampaignFleetAPI first = patrol(key), second = patrol(key);
            check(chases(first) && HefPatrolHails.canDemand(first) && HefPatrolHails.canDemand(second),
                    "A patrol that comes over makes the demand: " + key);
            HefPatrolHails.sync();
            check(chases(first) && chases(second), "Nothing is settled before they have spoken");

            // Pay the first one.
            memory(first).set(HefPatrolHails.DEMAND_ASKED, true, 7f);
            OdysseyStrandedFleetsScript.grantHegemonyPassage();
            check(!chases(first) && !chases(second), "Paying one patrol calls off both: " + key);
            check(!HefPatrolHails.canDemand(second), "and the other has nothing to ask");
            check(Math.abs(memory(second).getExpire(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE) - 14f) < 0.1f
                    || memory(second).getBoolean(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE), "for the length of the certificate");
            CampaignFleetAPI late = patrol(key);
            check(!chases(late), "A patrol that turns up later honours it too");
            OdysseyStrandedFleetsScript.revokeHegemonyPassage(second);
            check(chases(second), "Attacking the expedition ends it");

            // Refuse one.
            sector.unset(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE);
            here.clear();
            CampaignFleetAPI refused = patrol(key), other = patrol(key);
            check(canWalkAway(refused), "Before the hail the player may leave");
            memory(refused).set(HefPatrolHails.DEMAND_ASKED, true, 7f);
            HefPatrolHails.forceFight(refused);
            check(chases(refused) && !canWalkAway(refused), "A refused patrol fights");
            fighting.add(refused);
            HefPatrolHails.sync();
            check(chases(refused), "until the fight is over");
            fighting.clear();
            dialog = true;
            HefPatrolHails.sync();
            check(chases(refused), "and the dialog closed");
            dialog = false;
            HefPatrolHails.sync();
            check(!chases(refused) && !HefPatrolHails.canDemand(refused), "Then it leaves the player alone");
            check(chases(other) && HefPatrolHails.canDemand(other), "The other patrol still has its own say");
        }

        relation = 0f;

        // Even an old friendly save now uses the ordinary patrol rules.
        here.clear();
        level = RepLevel.FAVORABLE;
        CampaignFleetAPI friend = patrol("alpha_hegemony");
        check(HefPatrolHails.canDemand(friend), "Old favorable standing gives no exemption");
        HefPatrolHails.sync();
        check(chases(friend), "The patrol still makes its demand");
        transponder = false;
        check(!HefPatrolHails.FRIENDLY.equals(HefPatrolHails.kindFor(patrol("alpha_hegemony"))),
                "No friendly hail with the transponder off");
        level = RepLevel.INHOSPITABLE;
        transponder = true;
        check(HefPatrolHails.canDemand(patrol("pagasae_hegemony")), "Poor standing short of war gets the demand too");

        // War.
        here.clear();
        hostile = true;
        CampaignFleetAPI enemy = patrol("pagasae_hegemony");
        check(HefPatrolHails.HOSTILE_STRONGER.equals(HefPatrolHails.kindFor(enemy)), "At war they speak with the transponder on");
        check(!HefPatrolHails.canDemand(enemy), "and make no demand");
        memory(enemy).set(HefPatrolHails.ASKED, true, 7f);
        HefPatrolHails.sync();
        check(chases(enemy) && !canWalkAway(enemy), "After that every meeting is a fight");
        hostile = false;
        level = RepLevel.NEUTRAL;
    }

    static void crews() {
        here.clear();
        CampaignFleetAPI crew = fleet(null), paid = fleet(null), beggar = fleet(null);
        HefRequisitionCrews.configure(crew, false);
        HefRequisitionCrews.configure(paid, false);
        HefRequisitionCrews.configure(beggar, true);
        here.addAll(List.of(crew, paid, beggar));
        HefPatrolHails.sync();
        check(chases(crew) && HefRequisitionCrews.canAsk(crew), "A crew comes over to ask");
        for (CampaignFleetAPI each : here) memory(each).set(HefPatrolHails.CREW_ASKED, true, 7f);
        HefPatrolHails.forceFight(crew);
        check(!canWalkAway(crew), "Refused, it fights");
        HefRequisitionCrews.markPaid(paid);
        HefPatrolHails.sync();
        check(!chases(crew) && !HefRequisitionCrews.canAsk(crew), "Once away from it, it leaves the player alone");
        check(!chases(paid) && !memory(paid).contains(HefVossTrust.OURS), "A paid crew was already at peace");
        check(!memory(beggar).getBoolean(MemFlags.WILL_HASSLE_PLAYER)
                && memory(beggar).getBoolean(MemFlags.MEMORY_KEY_MAKE_FLEE_PLAYER), "Desperate crews flee");
    }

    static FleetMemberAPI ship(String name, int points, float cr, boolean mothballed) {
        RepairTrackerAPI repairs = mock(RepairTrackerAPI.class, (n, a) -> {
            if (n.equals("getBaseCR")) return cr;
            if (n.equals("applyCREvent")) lost.put(name, -(Float) a[0]);
            return null;
        });
        return mock(FleetMemberAPI.class, (n, a) -> {
            switch (n) {
                case "getFleetPointCost": return points;
                case "getRepairTracker": return repairs;
                case "isMothballed": return mothballed;
                case "getDeployCost": return 0.2f;
                case "getShipName": return name;
                case "getVariant": return mock(com.fs.starfarer.api.combat.ShipVariantAPI.class, (m, b) ->
                        m.equals("getHullSpec") ? mock(com.fs.starfarer.api.combat.ShipHullSpecAPI.class,
                                (k, c) -> k.equals("getHullNameWithDashClass") || k.equals("getDesignation") ? "Test-class" : null)
                                : m.equals("getFullDesignationWithHullName") ? "Test" : null);
            }
            return null;
        });
    }

    static float supplies, fuel;

    static void inspections() throws Exception {
        here.clear();
        sector.unset(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE);
        CampaignFleetAPI one = fleet(PeregriniPatrols.PAGASAE_KEY), two = fleet(PeregriniPatrols.ALPHA_KEY);
        here.addAll(List.of(one, two));
        HefPatrolHails.sync();
        check(memory(one).getBoolean(MemFlags.WILL_HASSLE_PLAYER) && memory(two).getBoolean(MemFlags.WILL_HASSLE_PLAYER)
                && PeregriniInspections.HASSLE_TYPE.equals(memory(one).getString(MemFlags.HASSLE_TYPE)),
                "Peregrinus patrols come over through vanilla's script");
        sector.set(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE, true, 14f);
        HefPatrolHails.sync();
        check(!PeregriniInspections.canInspect(one) && !memory(one).getBoolean(MemFlags.WILL_HASSLE_PLAYER),
                "not while the player is paid up");
        sector.unset(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE);
        hostile = true;
        check(!PeregriniInspections.canInspect(one), "nor at war");
        hostile = false;
        check(!PeregriniInspections.canInspect(patrol("pagasae_hegemony")), "and only Peregrinus");

        memory(one).set(MemFlags.MEMORY_KEY_PURSUE_PLAYER, true);
        check(PeregriniInspections.begin(one) && memory(one).getBoolean("$hassleComplete"), "The hail");
        HefPatrolHails.sync();
        check(!PeregriniInspections.begin(two) && !memory(two).getBoolean(MemFlags.WILL_HASSLE_PLAYER),
                "One inspection a month between them");

        // 100 points against the patrol's 50: ships worth at least 10 points.
        ships.add(ship("wreck", 40, 0.1f, true));
        for (int i = 0; i < 6; i++) ships.add(ship("s" + i, 10, 0.7f, false));
        Map<String, MemoryAPI> map = new HashMap<>();
        map.put(MemKeys.LOCAL, new com.fs.starfarer.campaign.rules.Memory());
        TextPanelAPI text = mock(TextPanelAPI.class, (n, a) -> n.equals("addParagraph") || n.equals("addPara")
                ? mock(LabelAPI.class, (m, b) -> null) : null);
        InteractionDialogAPI talk = mock(InteractionDialogAPI.class, (n, a) ->
                n.equals("getTextPanel") ? text : n.equals("getInteractionTarget") ? one : null);
        // Execute the actual commands for each salvage choice against the same cargo and fleet.
        var rules = DialoguePortraitCoverageRegression.readRules(Files.readString(Path.of("data/campaign/rules.csv")));
        String prefix = "chiefNavigatorPeregriniInspect";
        var cmd = new ChiefNavigatorHefHailCMD();
        for (var choice : Map.of("HideSupplies", new int[]{260, 30}, "HideFuel", new int[]{60, 130},
                "GiveAll", new int[]{0, 0}, "Save", new int[]{260, 130}).entrySet()) {
            supplies = 400f;
            fuel = 200f;
            lost.clear();
            String id = prefix + choice.getKey();
            String script = rules.get(id).get(3);
            check(script.endsWith("FireBest ChiefNavigatorPeregriniInspectResult"), id + " shows the boarding scene");
            for (String line : script.split("\n")) {
                if (!line.startsWith("ChiefNavigatorHefHailCMD ")) continue;
                check(cmd.execute(id, talk, Misc.tokenize(line.substring(line.indexOf(' ') + 1)), map), line);
            }
            check(supplies == choice.getValue()[0] && fuel == choice.getValue()[1], id + " cargo loss");
            if (choice.getKey().equals("Save")) {
                check(lost.isEmpty(), "Spending the story point prevents inspection damage");
            } else {
                check(lost.size() == 1 && !lost.containsKey("wreck"), "A fifth of the smaller fleet is damaged: " + lost);
                for (float cr : lost.values()) check(cr >= 0.1f && cr < 0.2f, "by half a deployment and up to 9%: " + cr);
            }
        }
        check(rules.get(prefix + "Result").get(3).equals("ChiefNavigatorHegemonyCMD grantPassage"),
                "Each payment grants the patrol certificate");

        memory(one).set(HegemonyExpeditionQuest.MET_NON_HOSTILE, true);
        PeregriniInspections.refuse(one);
        check(chases(one) && !canWalkAway(one), "Refused, it attacks");
        check(!memory(one).getBoolean(HegemonyExpeditionQuest.MET_NON_HOSTILE), "and the fight starts no war");
        fighting.add(one);
        HefPatrolHails.sync();
        check(chases(one), "until it is over");
        fighting.clear();
        HefPatrolHails.sync();
        check(!chases(one), "Then it lets the player go");
    }

    public static void main(String[] args) throws Exception {
        Global.setSettings(mock(SettingsAPI.class, (n, a) ->
                n.equals("getColor") ? java.awt.Color.WHITE : n.equals("getCommoditySpec")
                        ? mock(com.fs.starfarer.api.campaign.econ.CommoditySpecAPI.class,
                                (m, b) -> m.equals("getLowerCaseName") ? a[0] : null) : null));
        Global.setFactory(mock(FactoryAPI.class, (n, a) -> n.equals("createCargo")
                ? mock(CargoAPI.class, (m, b) -> m.equals("getStacksCopy") ? new ArrayList<CargoStackAPI>() : null) : null));
        FleetDataAPI data = mock(FleetDataAPI.class, (n, a) ->
                n.equals("getMembersListCopy") ? new ArrayList<>(ships) : null);
        LocationAPI[] where = new LocationAPI[1];
        MemoryAPI owned = new com.fs.starfarer.campaign.rules.Memory();
        owned.set("$chief_navigator_odyssey_authored_system_v1", true);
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
                case "getEffectiveStrength": return 200f;
                case "getFleetPoints": return 100;
                case "isTransponderOn": return transponder;
                case "isPlayerFleet": return true;
                case "getFleetData": return data;
                case "getCargo": return cargo;
                case "getContainingLocation": return where[0];
            }
            return null;
        });
        StarSystemAPI system = mock(StarSystemAPI.class, (n, a) -> {
            switch (n) {
                case "getFleets": return new ArrayList<>(here);
                case "getMemoryWithoutUpdate": return owned;
                case "getId": case "getOptionalUniqueId": return OdysseyExpanseSystem.PAGASAE_ID;
            }
            return null;
        });
        where[0] = system;
        FactionAPI hef = mock(FactionAPI.class, (n, a) -> {
            switch (n) {
                case "getId": return HegemonyExpeditionFaction.ID;
                case "isHostileTo": return hostile;
                case "getRelationship": return relation;
                case "getRelationshipLevel": return level;
            }
            return null;
        });
        CampaignUIAPI ui = mock(CampaignUIAPI.class, (n, a) -> n.equals("isShowingDialog") ? (Object) dialog : null);
        Global.setSector(mock(SectorAPI.class, (n, a) -> {
            switch (n) {
                case "getMemoryWithoutUpdate": return sector;
                case "getPlayerFleet": return player;
                case "getFaction": return hef;
                case "getCampaignUI": return ui;
                case "getStarSystems": return new ArrayList<>(List.of(system));
            }
            return null;
        }));
        OdysseyExpanseSystem.invalidateSystemLookupCache();
        patrols();
        crews();
        inspections();
        System.out.println("PASS HefPatrolPeaceRegression (" + checks + " checks)");
    }
}
