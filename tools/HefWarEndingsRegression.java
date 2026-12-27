package chiefnavigator.quest;

import chiefnavigator.campaign.DevouredRingEntityPlugin;
import com.fs.starfarer.api.FactoryAPI;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.comm.IntelManagerAPI;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.econ.EconomyAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import java.lang.reflect.Field;
import java.util.*;

/** HEF endings, legacy save compatibility, and the transfer of HorusWing's ships and stores. */
public final class HefWarEndingsRegression {
    static int checks;
    static final MemoryAPI sector = new com.fs.starfarer.campaign.rules.Memory();
    static final List<FleetMemberAPI> ships = new ArrayList<>();
    static final List<PersonAPI> officers = new ArrayList<>();
    static final Map<String, Float> costs = Map.of(Commodities.CREW, 1000f, Commodities.FUEL, 1000f,
            Commodities.SUPPLIES, 1000f, Commodities.HEAVY_MACHINERY, 100f, Commodities.PARTS, 60f);
    static final Map<String, Float> counts = new HashMap<>(costs);
    static boolean playerInAztlan;

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    static <T> T mock(Class<T> type, HefBattleEventRegression.Call call) {
        return HefBattleEventRegression.mock(type, call);
    }

    static int nextId;

    static FleetMemberAPI ship(String hull, boolean flagship, PersonAPI captain) {
        String id = "member" + (nextId++);
        ShipHullSpecAPI spec = mock(ShipHullSpecAPI.class, (n, a) -> n.equals("getBaseHullId") ? hull : null);
        PersonAPI[] cap = {captain};
        return mock(FleetMemberAPI.class, (n, a) -> {
            switch (n) {
                case "getHullSpec": return spec;
                case "getId": return id;
                case "getShipName": return "ISS " + id;
                case "getDeploymentPointsCost": return 10f;
                case "isFlagship": return flagship;
                case "getCaptain": return cap[0];
                case "setCaptain": cap[0] = (PersonAPI) a[0]; return null;
            }
            return null;
        });
    }

    static PersonAPI person(boolean isDefault) {
        return mock(PersonAPI.class, (n, a) -> n.equals("isDefault") ? isDefault : null);
    }

    static String key(Class<?> type, String field) throws Exception {
        Field f = type.getDeclaredField(field);
        f.setAccessible(true);
        return (String) f.get(null);
    }

    public static void main(String[] args) throws Exception {
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class,
                (n, a) -> switch (n) {
                    case "getColor" -> java.awt.Color.WHITE;
                    case "getCommoditySpec" -> mock(CommoditySpecAPI.class, (m,b) -> m.equals("getName") ? a[0] : null);
                    default -> null;
                }));
        FleetDataAPI data = mock(FleetDataAPI.class, (n, a) -> {
            switch (n) {
                case "getMembersListCopy": return new ArrayList<>(ships);
                case "removeFleetMember": ships.remove(a[0]); return null;
                case "addOfficer": officers.add((PersonAPI) a[0]); return null;
                case "removeOfficer": officers.remove(a[0]); return null;
            }
            return null;
        });
        CargoAPI cargo = mock(CargoAPI.class, (n, a) -> {
            switch (n) {
                case "getCommodityQuantity": return counts.getOrDefault(a[0], 0f);
                case "removeCommodity": counts.merge((String)a[0], -(Float)a[1], Float::sum); return null;
            }
            return null;
        });
        StarSystemAPI aztlan = mock(StarSystemAPI.class, (n, a) -> null);
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (n, a) -> {
            switch (n) {
                case "getFleetData": return data;
                case "getCargo": return cargo;
                case "getContainingLocation": return playerInAztlan ? aztlan : null;
            }
            return null;
        });
        com.fs.starfarer.api.campaign.econ.MarketAPI chicomoztoc = mock(
                com.fs.starfarer.api.campaign.econ.MarketAPI.class, (n, a) -> n.equals("getStarSystem") ? aztlan : null);
        EconomyAPI economy = mock(EconomyAPI.class,
                (n, a) -> n.equals("getMarket") && HefAztlanAmbush.CHICOMOZTOC.equals(a[0]) ? chicomoztoc : null);
        // Avi as the Ithaca contact FobIthacaContacts made at her arrest.
        MemoryAPI aviMemory = new com.fs.starfarer.campaign.rules.Memory();
        aviMemory.set(key(FobIthacaContacts.class, "STATIC_CONTACT_OWNER"), true);
        aviMemory.set(FobIthacaContacts.AVI_MARKER, true);
        String resident = key(FobIthacaContacts.class, "ITHACA_RESIDENT");
        aviMemory.set(resident, true);
        PersonAPI avi = mock(PersonAPI.class, (n, a) -> switch (n) {
            case "getMemoryWithoutUpdate" -> aviMemory;
            case "getId" -> FobIthacaContacts.AVI_PERSON_ID;
            default -> null;
        });
        MemoryAPI menelaus = new com.fs.starfarer.campaign.rules.Memory();
        menelaus.set(FobIthacaContacts.MENELAUS_MARKER, true);
        menelaus.set(resident, true);
        String[] portrait = {"helm"};
        PersonAPI commander = mock(PersonAPI.class, (n, a) -> switch (n) {
            case "getMemoryWithoutUpdate" -> menelaus;
            case "getId" -> MenelausTrial.PERSON_ID;
            case "setPortraitSprite" -> portrait[0] = (String)a[0];
            default -> null;
        });
        ImportantPeopleAPI people = mock(ImportantPeopleAPI.class, (n, a) -> {
            if (n.equals("getPerson")) {
                if (FobIthacaContacts.AVI_PERSON_ID.equals(a[0])) return avi;
                if (MenelausTrial.PERSON_ID.equals(a[0])) return commander;
            }
            return null;
        });
        List<FleetMemberAPI> transferred = new ArrayList<>();
        Map<String, Float> delivered = new HashMap<>();
        FleetDataAPI wingData = mock(FleetDataAPI.class, (n, a) -> switch (n) {
            case "addFleetMember" -> transferred.add((FleetMemberAPI)a[0]);
            case "getMembersListCopy" -> List.copyOf(transferred);
            case "setFlagship" -> {
                check(HefArmadaYard.isSilentRaptor((FleetMemberAPI)a[0]), "Avi commands her Eagle");
                yield null;
            }
            default -> null;
        });
        CargoAPI wingCargo = mock(CargoAPI.class, (n, a) -> {
            if (n.equals("addCommodity")) delivered.merge((String)a[0], (Float)a[1], Float::sum);
            return null;
        });
        CampaignFleetAPI wing = mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
            case "getFleetData" -> wingData;
            case "getCargo" -> wingCargo;
            case "setCommander" -> { check(a[0] == avi, "Avi commands HorusWing"); yield null; }
            default -> null;
        });
        Global.setFactory(mock(FactoryAPI.class, (n,a) -> {
            if (!n.equals("createEmptyFleet")) return null;
            check(a[0].equals(Factions.INDEPENDENT) && a[1].equals("HorusWing"), "independent fleet identity");
            return wing;
        }));
        List<HorusWingIntel> departures = new ArrayList<>();
        IntelManagerAPI manager = mock(IntelManagerAPI.class, (n,a) -> {
            if (n.equals("addIntel")) departures.add((HorusWingIntel)a[0]);
            return null;
        });
        List<String> messages = new ArrayList<>();
        CampaignUIAPI ui = mock(CampaignUIAPI.class, (n, a) -> {
            if (n.equals("addMessage")) messages.add((String) a[0]);
            return null;
        });
        Global.setSector(mock(SectorAPI.class, (n, a) -> {
            switch (n) {
                case "getMemoryWithoutUpdate": case "getMemory": return sector;
                case "getPlayerFleet": return player;
                case "getEconomy": return economy;
                case "getImportantPeople": return people;
                case "getCampaignUI": return ui;
                case "getIntelManager": return manager;
                case "addScript": check(!(a[0] instanceof HorusWingIntel), "No recurring survey script"); return null;
                case "getClock": return mock(CampaignClockAPI.class, (m,b) -> m.equals("convertToDays") ? b[0] : null);
            }
            return null;
        }));

        // Daud's stand-down: a full war screen and the Aztlan ambush destroyed.
        String started = key(HegemonyExpeditionQuest.class, "STARTED");
        sector.set(started, true);
        check(!HegemonyExpeditionQuest.isStandDownReady(), "Daud cannot be asked before the war screen is full");
        sector.set(HefWarIntel.FINAL_READY, true);
        check(!HegemonyExpeditionQuest.isStandDownReady(), "nor before the Aztlan ambush is destroyed");
        check(!HefAztlanAmbush.isDue(), "the ambush waits for the player to reach Aztlan");
        playerInAztlan = true;
        check(!HefAztlanAmbush.isDue(), "the Aztlan interception stays suspended");
        BattleAPI fought = mock(BattleAPI.class, (n, a) -> n.equals("isPlayerInvolved") ? true : null);
        BattleAPI notFought = mock(BattleAPI.class, (n, a) -> null);
        MemoryAPI ambushMemory = new com.fs.starfarer.campaign.rules.Memory();
        ambushMemory.set(HefAztlanAmbush.MARKER, true);
        CampaignFleetAPI ambush = mock(CampaignFleetAPI.class, (n, a) -> n.equals("getMemoryWithoutUpdate") ? ambushMemory : null);
        CampaignFleetAPI other = mock(CampaignFleetAPI.class,
                (n, a) -> n.equals("getMemoryWithoutUpdate") ? new com.fs.starfarer.campaign.rules.Memory() : null);
        HefAztlanAmbush.onFleetDespawned(other, FleetDespawnReason.DESTROYED_BY_BATTLE, fought);
        HefAztlanAmbush.onFleetDespawned(ambush, FleetDespawnReason.DESTROYED_BY_BATTLE, notFought);
        HefAztlanAmbush.onFleetDespawned(ambush, FleetDespawnReason.PLAYER_FAR_AWAY, fought);
        check(!HefAztlanAmbush.isBeaten(), "only the ambush destroyed in the player's battle counts");
        HefAztlanAmbush.onFleetDespawned(ambush, FleetDespawnReason.DESTROYED_BY_BATTLE, fought);
        check(!HefAztlanAmbush.isBeaten() && messages.isEmpty(), "old interceptions cannot unlock Daud");
        check(!HefAztlanAmbush.isDue(), "it does not come back");
        check(!HegemonyExpeditionQuest.isStandDownReady(), "Daud route is suspended");
        sector.set(HegemonyExpeditionQuest.STOOD_DOWN, true);
        sector.set(key(HegemonyExpeditionQuest.class, "DONE"), true);
        check(!HegemonyExpeditionQuest.isStandDownReady(), "and only once");
        check(HefAztlanAmbush.targetDP(10f) == 50f && HefAztlanAmbush.targetDP(500f) == 240f
                && HefAztlanAmbush.targetDP(120f) == 120f, "the ambush matches the player's fleet, 50 to 240 DP");

        // Avi, arrested and at Ithaca.
        check(!AviColonyQuest.canRecruit(), "Avi cannot be recruited before her arrest");
        sector.set(AviColonyQuest.CAPTURED, true);
        check(AviColonyQuest.canRecruit() && !AviColonyQuest.pathKnown(), "recruitment independent of the scan");
        check(AviColonyQuest.vossAlive(), "Daud spares Voss");
        sector.set(HegemonyExpeditionQuest.VOSS_KILLED, true);
        check(!AviColonyQuest.vossAlive(), "the combat ending changes the Voss response");
        for (int seed = 0; seed < 50; seed++) {
            sector.unset(AviColonyQuest.GREETINGS);
            Random random = new Random(seed);
            int firstHello = AviColonyQuest.greeting(random, 4, 1);
            check(firstHello != 1, "no Again on first visit");
            check(Set.of(firstHello, AviColonyQuest.greeting(random, 4, 1), AviColonyQuest.greeting(random, 4, 1),
                    AviColonyQuest.greeting(random, 4, 1)).equals(Set.of(0, 1, 2, 3)),
                    "all four greetings including the blue spark shuffle without replacement");
        }
        sector.set(AviColonyQuest.RECRUITED, true);
        check(!AviColonyQuest.canRecruit() && !AviColonyQuest.isAtIthaca()
                && AviColonyQuest.fleetInteractionsUnlocked(), "employment closes the brig");
        sector.unset(AviColonyQuest.RECRUITED);
        DevouredRingEntityPlugin.recordPathInformation();
        // Keep both penalties set all the way through the actual expedition transfer.
        sector.set("$chief_navigator_original_expedition_broken_v1", true);
        sector.set("$chief_navigator_original_expedition_over_limit", true);
        check(AviColonyQuest.canRecruit() && AviColonyQuest.isDreamOpen(),
                "old roster and deployment penalties leave both choices open");

        FleetMemberAPI flag = ship("venture", true, null);
        FleetMemberAPI eagle = ship(HefArmadaYard.SILENT_RAPTOR_HULL, false, null);
        FleetMemberAPI tanker = ship("phaeton", false, null);
        FleetMemberAPI freighter = ship("buffalo", false, null);
        FleetMemberAPI survey = ship("apogee", false, null);
        ships.addAll(List.of(flag, tanker, freighter, survey));
        check(!AviColonyQuest.canFulfilDream(null), "requires her actual Eagle");
        ships.add(eagle);
        check(!AviColonyQuest.canFulfilDream("venture_buffalo"), "never transfer the flagship");
        check(AviColonyQuest.canFulfilDream("apogee_buffalo"), "complete four-ship fleet");
        sector.unset(DevouredRingEntityPlugin.PATH_INFORMATION_GAINED);
        check(!AviColonyQuest.pathKnown() && !AviColonyQuest.fulfilDream("apogee_buffalo", null),
                "cannot pay via a hidden option");
        DevouredRingEntityPlugin.recordPathInformation();
        check(AviColonyQuest.pathKnown() && AviColonyQuest.canRecruit()
                && AviColonyQuest.canFulfilDream(null) && !AviColonyQuest.requirements(null).contains("50 DP"),
                "after the scan the expedition requires only its actual ships and cargo");
        for (String id : costs.keySet()) {
            counts.put(id, costs.get(id) - 1);
            check(!AviColonyQuest.canFulfilDream(null) && !AviColonyQuest.fulfilDream("apogee_buffalo", null)
                    && transferred.isEmpty() && ships.size() == 5, "one short of " + id + " consumes nothing");
            counts.put(id, costs.get(id));
        }
        check(!AviColonyQuest.fulfilDream("valkyrie", null) && !AviColonyQuest.fulfilDream(null, null),
                "cannot pay with an old or unspecified package");
        FleetMemberAPI officerShip = ship("venture", false, person(false));
        FleetMemberAPI plainShip = ship("venture", false, null);
        FleetMemberAPI tarsus = ship("tarsus", false, null);
        ships.addAll(List.of(officerShip, plainShip, tarsus, ship("colossus", false, null)));
        for (String c : List.of("apogee", "venture")) {
            for (String f : List.of("buffalo", "tarsus", "colossus")) {
                check(AviColonyQuest.canFulfilDream(c + "_" + f), "supports " + c + " and " + f);
            }
        }
        check(AviColonyQuest.requirements("venture_tarsus").contains(plainShip.getShipName()), "preview names the selected ship");
        check(AviColonyQuest.fulfilDream("venture_tarsus", null), "departure");
        check(transferred.equals(List.of(plainShip, tanker, tarsus, eagle))
                && ships.containsAll(List.of(flag, survey, freighter, officerShip)), "only the chosen four ships leave");
        check(costs.equals(delivered) && counts.values().stream().allMatch(v -> v == 0f),
                "all five cargo costs transferred exactly");
        check(AviColonyQuest.isExpeditionSent() && !AviColonyQuest.isAtIthaca()
                && !AviColonyQuest.isRecruited() && !AviColonyQuest.fleetInteractionsUnlocked()
                && !officers.contains(avi) && sector.getBoolean(AviColonyQuest.RELEASED),
                "Avi leads the expedition instead of joining");
        check(!aviMemory.contains(resident) && !menelaus.contains(resident)
                && portrait[0].equals("graphics/portraits/portrait_ai2b.png"), "both contacts gone, Alpha Core portrait");
        check(departures.size() == 1 && !AviColonyQuest.fulfilDream("apogee_buffalo", null)
                && !AviColonyQuest.canRecruit() && !AviColonyQuest.recruit(null), "exclusive outcomes, no repeats");
        HorusWingIntel record = departures.get(0);
        check(record.isDone() && !record.shouldRemoveIntel(), "Retire legacy timers and keep the entry");
        for (int month = 0; month < 12; month++) record.advance(30f);
        check(record.latest().contains("Orion Sector"), "A year passes without new reports");
        List<String> lines = new ArrayList<>();
        record.createSmallDescription(mock(com.fs.starfarer.api.ui.TooltipMakerAPI.class, (n, a) -> {
            if (n.equals("addPara")) lines.add((String) a[0]);
            return null;
        }), 500f, 400f);
        check(lines.size() == 5 && lines.stream().noneMatch(s -> s.contains("Next report")),
                "Only the departure summary and four ships are displayed");

        System.out.println("PASS HefWarEndingsRegression (" + checks + " checks)");
    }
}
