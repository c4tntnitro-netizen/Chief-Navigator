package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.comm.IntelManagerAPI;
import com.fs.starfarer.api.campaign.econ.EconomyAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.ShipRecoverySpecialData;
import com.fs.starfarer.api.impl.campaign.ExplosionEntityPlugin.ExplosionFleetDamage;
import com.fs.starfarer.api.impl.campaign.ExplosionEntityPlugin.ExplosionParams;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import org.lwjgl.util.vector.Vector2f;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.campaign.rules.Memory;
import data.campaign.rulecmd.ChiefNavigatorHefQuestCMD;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import static chiefnavigator.quest.HefBattleEventRegression.mock;
import static chiefnavigator.quest.HefObjective.Step.*;

/** Walk the event and its live map/recommendations using real game memory and BaseEventIntel.
 * Fleet creation, combat and the actual UI are covered separately or need in-game testing. */
public final class HefCampaignRegression {
    static int checks;
    static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    final MemoryAPI state = new Memory();
    final List<IntelInfoPlugin> entries = new ArrayList<>();
    final Map<String, SectorEntityToken> entities = HefCommsRegression.entities;
    final StarSystemAPI alpha = HefCommsRegression.system(OdysseyExpanseSystem.SYSTEM_ID);
    final StarSystemAPI pagasae = HefCommsRegression.system(OdysseyExpanseSystem.PAGASAE_ID);
    final StarSystemAPI ithacaSystem = HefCommsRegression.system(OdysseyExpanseSystem.ASHEN_VERGE_ID);
    final StarSystemAPI aztlan = HefCommsRegression.system("aztlan");
    final StarSystemAPI troy = HefCommsRegression.system(TroyArrivalScript.SYSTEM_ID);
    StarSystemAPI here = alpha;
    SectorEntityToken base, cambra, depot, relay, ithaca, chicomoztoc;
    float rep, samples, day;
    int packages;
    boolean dialog, allowScene;
    int sceneAttempts;
    BattleAPI playerBattle;
    CampaignFleetAPI inTransit;
    final List<EveryFrameScript> scripts = new ArrayList<>();
    final List<FleetMemberAPI> roster = new ArrayList<>();
    final List<MarketAPI> storageMarkets = new ArrayList<>();
    HefWarIntel intel;

    SectorEntityToken entity(String id, String type) {
        MemoryAPI local = new Memory();
        SectorEntityToken token = mock(CustomCampaignEntityAPI.class, (n, a) -> switch (n) {
            case "getId" -> id;
            case "getContainingLocation" -> ithaca != null && id.equals(ithaca.getId()) ? ithacaSystem : alpha;
            case "getMemoryWithoutUpdate" -> local;
            case "getCustomEntityType" -> type;
            case "getLocation" -> new Vector2f(50f, 100f);
            default -> null;
        });
        entities.put(id, token);
        return token;
    }

    void checkPalatineGone() {
        check(OdysseyExpanseSystem.findHegemonyFobBattlestation(alpha) == null
                && OdysseyExpanseSystem.ensureHegemonyFobBattlestation(alpha) == null,
                "Palatine leaves no wreck and cannot be recreated");
        int blasts = 0;
        for (SectorEntityToken entity : entities.values()) {
            if (entity.getMemoryWithoutUpdate().get("$testExplosion") instanceof ExplosionParams fx) {
                check(fx.where == alpha && fx.loc.x == 50f && fx.loc.y == 100f
                        && fx.damage == ExplosionFleetDamage.NONE, "The explosion is local and harmless");
                blasts++;
            }
        }
        check(blasts == 1, "One explosion at Palatine");
    }

    HefCampaignRegression() throws Exception {
        this(true);
    }

    HefCampaignRegression(boolean arrived) throws Exception {
        entities.clear();
        HefCommsRegression.installSettings();
        base = entity(OdysseyExpanseSystem.HEGEMONY_FOB_ID, VossCountryHomeRegression.fobType());
        cambra = entity(HefSiteDefense.CAMBRA_ID, "station");
        cambra.getMemoryWithoutUpdate().set(HegemonyExpeditionSites.MANNED_KEY, true);
        depot = entity("chief_navigator_hef_depot_ossa", "depot");
        depot.getMemoryWithoutUpdate().set(HegemonyExpeditionSites.SITE_KEY, "depot");
        relay = entity(HefCommsRelays.RELAY_PREFIX + "0", "relay");
        relay.getMemoryWithoutUpdate().set(HefCommsRelays.RELAY_KEY, true);
        ithaca = entity(key("FOB_ITHACA_ID"), key("FOB_ITHACA_TYPE"));
        ithaca.getMemoryWithoutUpdate().set(key("FOB_ITHACA_OWNER_MARKER"), true);
        chicomoztoc = entity("chicomoztoc", "planet");
        CargoAPI cargo = mock(CargoAPI.class, (n, a) -> {
            if (n.equals("getQuantity")) return samples;
            if (n.equals("removeItems")) samples -= (Float) a[2];
            if (n.equals("addSpecial")) {
                if (HegemonyExpeditionQuest.PACKAGE_ID.equals(((SpecialItemData) a[0]).getId())) packages++;
                else samples += (Float) a[1];
            }
            return null;
        });
        FleetDataAPI playerShips = mock(FleetDataAPI.class, (n, a) -> switch (n) {
            case "getMembersListCopy", "getSnapshot" -> new ArrayList<>(roster);
            case "addFleetMember" -> roster.add((FleetMemberAPI) a[0]);
            default -> null;
        });
        var playerFaction = mock(FactionAPI.class, (n, a) -> n.equals("isPlayerFaction") ? true : null);
        var playerMemory = new Memory();
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
            case "getAbilities" -> Map.of();
            case "getFaction" -> playerFaction;
            case "getMemoryWithoutUpdate" -> playerMemory;
            case "getFleetData" -> playerShips;
            case "getBattle" -> playerBattle;
            case "getContainingLocation" -> here;
            case "getCargo" -> cargo;
            case "isPlayerFleet" -> true;
            default -> null;
        });
        IntelManagerAPI manager = mock(IntelManagerAPI.class, (n, a) -> {
            if (n.equals("addIntel")) entries.add((IntelInfoPlugin) a[0]);
            if (n.equals("removeIntel")) entries.remove(a[0]);
            if (n.equals("getIntel")) return entries.stream().filter(((Class<?>) a[0])::isInstance).toList();
            return null;
        });
        MarketAPI market = mock(MarketAPI.class, (n, a) -> switch (n) {
            case "getStarSystem" -> aztlan;
            case "getPrimaryEntity" -> chicomoztoc;
            default -> null;
        });
        EconomyAPI economy = mock(EconomyAPI.class, (n, a) -> switch (n) {
            case "getMarket" -> market;
            case "getMarketsCopy" -> new ArrayList<>(storageMarkets);
            default -> null;
        });
        MemoryAPI personMemory = new Memory();
        personMemory.set(HefWarEndingsRegression.key(FobIthacaContacts.class, "STATIC_CONTACT_OWNER"), true);
        personMemory.set(FobIthacaContacts.AVI_MARKER, true);
        PersonAPI avi = mock(PersonAPI.class, (n, a) -> n.equals("getMemoryWithoutUpdate") ? personMemory : null);
        ImportantPeopleAPI people = mock(ImportantPeopleAPI.class, (n, a) -> n.equals("getPerson") ? avi : null);
        FactionAPI hef = mock(FactionAPI.class, (n, a) -> {
            if (n.equals("setRelationship")) rep = (Float) a[1];
            return switch (n) {
                case "getRelationship" -> rep;
                case "isHostileTo" -> rep <= -0.5f;
                case "getId" -> HegemonyExpeditionFaction.ID;
                default -> null;
            };
        });
        FactionAPI core = mock(FactionAPI.class, (n, a) ->
                n.equals("createRandomPerson") ? mock(PersonAPI.class, (m, b) -> null) : null);
        CampaignClockAPI clock = mock(CampaignClockAPI.class, (n, a) -> switch(n) {
            case "getTimestamp" -> (Object) (long) (day * 1000f);
            case "getElapsedDaysSince" -> (Object) (day - (Long) a[0] / 1000f);
            default -> null;
        });
        CampaignUIAPI ui = mock(CampaignUIAPI.class, (n, a) -> switch (n) {
            case "isShowingDialog" -> dialog;
            case "showInteractionDialog" -> {
                check(a[1] == player, "the victory scene uses the surviving player's fleet");
                sceneAttempts++;
                yield allowScene;
            }
            default -> null;
        });
        Global.setSector(mock(SectorAPI.class, (n, a) -> switch (n) {
            case "addTransientScript" -> scripts.add((EveryFrameScript) a[0]);
            case "hasTransientScript" -> scripts.stream().anyMatch(((Class<?>) a[0])::isInstance);
            case "getMemory", "getMemoryWithoutUpdate" -> state;
            case "getIntelManager" -> manager;
            case "getClock" -> clock;
            case "getPlayerFleet" -> player;
            case "getEntityById" -> inTransit != null && inTransit.getId().equals(a[0]) ? inTransit : null;
            case "getStarSystems", "getAllLocations" -> List.of(alpha, pagasae, ithacaSystem);
            case "getFaction" -> HegemonyExpeditionFaction.ID.equals(a[0]) ? hef
                    : Factions.HEGEMONY.equals(a[0]) ? core : null;
            case "getImportantPeople" -> people;
            case "getCampaignUI" -> ui;
            case "getEconomy" -> economy;
            default -> null;
        }));
        state.set(HefRequisitionCrews.INSTALLED, true);
        rep = arrived ? 0f : -0.6f;
        HegemonyExpeditionQuest.sync(null);
        check(entries.isEmpty() && !HegemonyExpeditionQuest.isActive()
                && !state.getBoolean(HegemonyExpeditionQuest.LOCKED)
                && !PeregriniFleets.guardDeployed(), "no conflict or escort before arrival");
        if (!arrived) {
            rep = 0f;
            HegemonyExpeditionQuest.sync(null);
            check(rep == -0.6f, "pre-arrival losses persist");
            return;
        }
        state.set(HefRequisitionCrews.HEGEMONY_ARRIVED, true);
        HegemonyExpeditionQuest.sync(null);
        intel = HefWarIntel.get();
        check(intel != null && intel.hasSmallDescription() && !intel.hasLargeDescription(), "arrival briefing");
        List<String> briefing = new ArrayList<>();
        intel.createSmallDescription(mock(TooltipMakerAPI.class, (n, a) -> {
            if (n.equals("addPara")) briefing.add(String.format((String) a[0], (Object[]) a[3]));
            return null;
        }), 350f, 500f);
        check(briefing.equals(List.of("Admiral Voss commands the expedition from Palatine in Alpha Odyssey. "
                + "Commodore Muratani Avi established a base at Pagasae.")), "HEF arrival names both bases");
        expect(CONTACT, base, 0);
    }

    static String key(String name) throws Exception {
        return HefWarEndingsRegression.key(OdysseyExpanseSystem.class, name);
    }

    void storedCountryHome() throws Exception {
        String key = HefWarEndingsRegression.key(FobIthacaStorageDialog.class, "CARGO_KEY");
        var ship = VossCountryHomeRegression.ship(CountryHome.HULL_ID);
        FleetDataAPI ships = mock(FleetDataAPI.class, (n, a) -> n.equals("getMembersListCopy") ? List.of(ship) : null);
        CargoAPI cargo = mock(CargoAPI.class, (n, a) -> n.equals("getMothballedShips") ? ships : null);
        var yard = entity(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID, "yard");
        check(!CountryHome.playerHasShip() && !FobIthacaStorageDialog.hasStore(ithaca)
                && !FobIthacaStorageDialog.hasStore(yard), "Checking ownership creates no storage");
        for (var station : List.of(ithaca, yard)) {
            station.getMemoryWithoutUpdate().set(key, cargo);
            check(CountryHome.playerHasShip(), "Stored Country Home at " + station.getId());
            station.getMemoryWithoutUpdate().unset(key);
        }
        var storage = mock(com.fs.starfarer.api.campaign.econ.SubmarketAPI.class,
                (n, a) -> n.equals("getCargoNullOk") ? cargo : null);
        storageMarkets.add(mock(MarketAPI.class, (n, a) -> n.equals("getSubmarket")
                && com.fs.starfarer.api.impl.campaign.ids.Submarkets.SUBMARKET_STORAGE.equals(a[0]) ? storage : null));
        check(CountryHome.playerHasShip(), "Country Home in market storage");
        storageMarkets.clear();
        check(!CountryHome.playerHasShip(), "No stale ownership after removal");
    }

    void recoveredCountryHome(boolean stored) throws Exception {
        String life = "degraded_life_support";
        var previous = Global.getSettings();
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n,a) -> {
            if (!n.equals("getHullModSpec")) return null;
            String id = (String) a[0];
            return mock(com.fs.starfarer.api.loading.HullModSpecAPI.class, (m,b) ->
                    m.equals("hasTag") && switch ((String)b[0]) {
                        case "dmod" -> life.equals(id) || "damaged_mounts".equals(id);
                        case "notAuto" -> life.equals(id);
                        default -> false;
                    });
        }));
        try {
            var base = mock(ShipHullSpecAPI.class, (n,a) -> switch(n) {
                case "getBaseHullId" -> CountryHome.HULL_ID;
                case "getBuiltInMods" -> List.of("automated","chief_navigator_defense_swarm");
                default -> null;
            });
            var damaged = mock(ShipHullSpecAPI.class, (n,a) -> switch(n) {
                case "getBaseHullId" -> CountryHome.HULL_ID;
                case "getBuiltInMods" -> base.getBuiltInMods();
                case "isDefaultDHull" -> true;
                case "getDParentHull" -> base;
                default -> null;
            });
            class Fit {
                ShipHullSpecAPI hull = damaged;
                final Set<String> mods = new LinkedHashSet<>();
                final ShipVariantAPI api = mock(ShipVariantAPI.class, (n,a) -> switch(n) {
                    case "getHullSpec" -> hull;
                    case "setHullSpecAPI" -> hull = (ShipHullSpecAPI)a[0];
                    case "getHullMods" -> mods;
                    case "getSuppressedMods" -> Set.of();
                    case "hasHullMod" -> mods.contains(a[0]);
                    case "addMod" -> mods.add((String)a[0]);
                    case "removeMod", "removePermaMod" -> mods.remove(a[0]);
                    case "clone" -> { Fit copy = new Fit(); copy.mods.addAll(mods); yield copy.api; }
                    default -> null;
                });
            }
            Fit old = new Fit();
            old.mods.addAll(List.of("chief_navigator_defense_swarm", "heavyarmor", life));
            if (stored) old.mods.addAll(List.of("automated", "damaged_mounts"));
            ShipVariantAPI[] current = {old.api};
            int[] changes = {0};
            var member = mock(FleetMemberAPI.class, (n,a) -> switch(n) {
                case "getHullSpec" -> current[0].getHullSpec();
                case "getVariant" -> current[0];
                case "setVariant" -> { current[0] = (ShipVariantAPI)a[0]; changes[0]++; yield null; }
                default -> null;
            });
            if (stored) {
                var ships = mock(FleetDataAPI.class, (n,a) -> n.equals("getMembersListCopy") ? List.of(member) : null);
                var cargo = mock(CargoAPI.class, (n,a) -> n.equals("getMothballedShips") ? ships : null);
                ithaca.getMemoryWithoutUpdate().set(HefWarEndingsRegression.key(FobIthacaStorageDialog.class, "CARGO_KEY"), cargo);
            } else roster.add(member);
            state.set(CountryHome.WRECK_CREATED, true);
            CountryHome.reconcileRecoveredShip();
            CountryHome.reconcileRecoveredShip();
            check(changes[0] == 1 && Misc.isAutomated(member) && !current[0].hasHullMod(life)
                    && current[0].hasHullMod("chief_navigator_defense_swarm") && current[0].hasHullMod("heavyarmor"),
                    "old Country Home keeps its fit, gains automation and loses the crew D-mod once");
            check(current[0].hasHullMod("damaged_mounts") == stored && current[0].getHullSpec() == (stored ? damaged : base),
                    "only restore the clean hull if no other D-mod remains");
        } finally {
            Global.setSettings(previous);
        }
    }

    void retireStores() throws Exception {
        String key = HefWarEndingsRegression.key(FobIthacaStorageDialog.class, "CARGO_KEY");
        List<FleetMemberAPI> ships = new ArrayList<>();
        ships.add(VossCountryHomeRegression.ship("eagle"));
        FleetDataAPI mothballed = mock(FleetDataAPI.class, (n, a) -> {
            if (n.equals("getMembersListCopy")) return new ArrayList<>(ships);
            if (n.equals("clear")) ships.clear();
            return null;
        });
        CargoAPI stores = mock(CargoAPI.class, (n, a) -> switch (n) {
            case "getMothballedShips" -> mothballed;
            case "isEmpty" -> true; // A store containing only ships is still worth transferring.
            default -> null;
        });
        int[] transfers = {0};
        CargoAPI destination = mock(CargoAPI.class, (n, a) -> {
            if (n.equals("addAll")) {
                check(a[0] == stores && Boolean.TRUE.equals(a[1]) && ships.size() == 1,
                        "transfer includes the player's ships");
                transfers[0]++;
            }
            return null;
        });
        base.getMemoryWithoutUpdate().set(key, stores);
        ithaca.getMemoryWithoutUpdate().set(key, destination);
        state.set(HefVossTrust.ACCESS, true);
        entities.remove(ithaca.getId());
        HefVossTrust.sync();
        check(!state.getBoolean(HefVossTrust.ACCESS) && state.getBoolean(HefVossTrust.TRANSFER_PENDING)
                && ships.size() == 1 && transfers[0] == 0, "old access closes while Ithaca is unavailable");
        entities.put(ithaca.getId(), ithaca);
        HefVossTrust.sync();
        HefVossTrust.sync();
        check(ships.isEmpty() && transfers[0] == 1 && !state.contains(HefVossTrust.TRANSFER_PENDING),
                "Ithaca receives the store exactly once");
    }

    SectorEntityToken wall() {
        var token = entity(DriftingWallEncounter.FLEET_ID, "chief_navigator_drifting_wall_station");
        token.getMemoryWithoutUpdate().set(DriftingWallEncounter.MARKER, true);
        return token;
    }

    boolean reportToKleon(SectorEntityToken target) {
        return reportToKleon(target, "chief_navigator_hef_palatine_traded");
    }

    boolean reportToKleon(SectorEntityToken target, String reply) {
        var local = new Memory();
        local.set(FobIthacaContacts.SPARTAN_CAPTAIN_MARKER, true);
        local.set("$option", reply);
        var captain = mock(PersonAPI.class, (n, a) -> switch (n) {
            case "getId" -> FobIthacaContacts.SPARTAN_CAPTAIN_PERSON_ID;
            case "getMemoryWithoutUpdate" -> local;
            default -> null;
        });
        var plugin = mock(InteractionDialogPlugin.class, (n, a) -> n.equals("getContext") ? captain : null);
        var dialog = mock(InteractionDialogAPI.class, (n, a) -> switch (n) {
            case "getPlugin" -> plugin;
            case "getInteractionTarget" -> target;
            default -> null;
        });
        return new ChiefNavigatorHefQuestCMD().execute("test", dialog,
                List.of(new Misc.Token("reportPalatine", Misc.TokenType.LITERAL)),
                Map.of(com.fs.starfarer.api.campaign.rules.MemKeys.LOCAL, local));
    }

    void expect(HefObjective.Step step, SectorEntityToken target, int points) {
        check(intel.objective().step == step, "expected " + step + ", saw " + intel.objective().step);
        check(intel.getMapLocation(null) == target, "map target for " + step);
        check(intel.getProgress() == points, "score at " + step + " was " + intel.getProgress());
        if (!HegemonyExpeditionQuest.isActive()) return;
        var action = new ChiefNavigatorHefQuestCMD();
        List<Misc.Token> tokens = List.of(new Misc.Token("objective", Misc.TokenType.LITERAL),
                new Misc.Token(step.name(), Misc.TokenType.LITERAL));
        check(action.execute("test", null, tokens, Map.of()), "Kleon's rule matches " + step);
        List<String> text = new ArrayList<>();
        TooltipMakerAPI view = mock(TooltipMakerAPI.class, (n, a) -> {
            if (n.equals("addPara")) text.add((String) a[0]);
            if (n.equals("addButton")) check(!a[0].toString().contains("tactical"), "no tactics toggle");
            return null;
        });
        for (HefWarIntel.Stage stage : HefWarIntel.Stage.values()) intel.addStageDescriptionWithImage(view, stage);
        String order = step == REPORT_PALATINE
                ? "Report Palatine's destruction to " + FobIthacaContacts.commanderName() + " at FOB Ithaca"
                : step.title;
        check(text.equals(List.of(order)), "exactly one current order " + step + text);
        if (step == PALATINE) check(text.equals(List.of("Palatine")), "Palatine objective uses the station name alone");
        intel.afterStageDescriptions(view);
        var totals = new LinkedHashMap<String, Integer>();
        var gains = intel.getFactors();
        check(gains.size() <= 6, "bounded points log");
        if (points < 100 && !state.getBoolean(HefWarIntel.FINAL_READY)) {
            for (int i = gains.size() - 1; i >= 0; i--) {
                var gain = gains.get(i);
                totals.merge(gain.getDesc(intel), gain.getProgress(intel), Integer::sum);
            }
        }
        List<String> expected = new ArrayList<>(List.of(order));
        if (!totals.isEmpty()) expected.add("Recent points");
        totals.forEach((description, score) -> expected.add("+" + score + "   " + description));
        check(text.equals(expected), "only grouped recent credits before the finish " + text);
    }

    void war() {
        rep = -0.6f;
        state.set(TroyAnchorageSiege.PLANTED, true);
        HegemonyExpeditionQuest.sync(null);
        check(intel == HefWarIntel.get() && entries.size() == 1 && intel.hasLargeDescription()
                && !intel.hasSmallDescription() && HegemonyExpeditionQuest.isActive(), "same entry at war");
    }

    void kill(CampaignFleetAPI fleet) {
        HefWarIntel.onFleetDespawned(fleet, FleetDespawnReason.DESTROYED_BY_BATTLE, HefWarRegression.battle(true));
    }

    class Guard {
        final MemoryAPI local = new Memory();
        final Vector2f position = new Vector2f(950f, 100f);
        SectorEntityToken focus;
        float radius, angle;
        int orbits;
        Boolean locked;
        final OrbitAPI orbit = mock(OrbitAPI.class, (n,a) -> null);

        CampaignFleetAPI fleet(String id) {
            return mock(CampaignFleetAPI.class, (n,a) -> switch (n) {
                case "getId" -> id;
                case "getMemoryWithoutUpdate" -> local;
                case "getLocation" -> position;
                case "getRadius" -> 60f;
                case "getContainingLocation" -> alpha;
                case "getOrbitFocus" -> focus;
                case "getOrbit" -> focus == null ? null : orbit;
                case "getCircularOrbitRadius" -> radius;
                case "getCircularOrbitAngle" -> angle;
                case "setCircularOrbitAngle" -> angle = (float) a[0];
                case "setDoNotAdvanceAI" -> locked = (Boolean) a[0];
                case "setLocation" -> { position.set((float)a[0], (float)a[1]); yield null; }
                case "setCircularOrbit" -> {
                    focus = (SectorEntityToken)a[0]; angle = (float)a[1]; radius = (float)a[2]; orbits++; yield null;
                }
                default -> null;
            });
        }
    }

    void campaign() throws Exception {
        check(!PeregriniFleets.guardDeployed() && PeregriniFleets.huntsActive(), "only Knot hunts remain");
        state.set(HefVossTrust.ACCESS, true);
        expect(CONTACT, base, 0);
        HefVossTrust.sync();
        check(!state.getBoolean(HefVossTrust.ACCESS), "retire legacy access before opening the base");
        kill(HefWarRegression.flagged(HefRequisitionCrews.MARKER));
        war();
        expect(RELAY, relay, 0);
        CampaignFleetAPI guard = HefWarRegression.seeded(HefCommsRelays.PATROL_KEY);
        BattleAPI ally = mock(BattleAPI.class, (n, a) -> switch (n) {
            case "hasSnapshots", "isPlayerInvolved" -> true;
            case "getNonPlayerSideSnapshot" -> List.of();
            default -> null;
        });
        HefWarIntel.onFleetDespawned(guard, FleetDespawnReason.DESTROYED_BY_BATTLE, ally);
        check(intel.getProgress() == 0, "an ally lost in combat gives no points");
        kill(guard);
        kill(guard);
        check(HefCommsRelays.takeSample(relay) && HefCommsRelays.isEncryptionBroken(), "Sinni decrypts at extraction");
        check(!HefCommsRelays.takeSample(relay), "no repeat credit");
        expect(SUPPLY, depot, 11);
        kill(HefWarRegression.flagged(HefQShipRouteManager.MARKER));
        CampaignFleetAPI disguised = HefWarRegression.flagged(HefRequisitionCrews.MARKER);
        disguised.getMemoryWithoutUpdate().set(HefQShipRouteManager.MARKER, true);
        kill(disguised);
        check(intel.getProgress() == 26, "disguised salvage crew remains worth 5");
        for (int i=0; i<2; i++) kill(HefWarRegression.flagged(HefQShipRouteManager.MARKER));
        SectorEntityToken yard = entity(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID, "yard");
        yard.getMemoryWithoutUpdate().set(HegemonyExpeditionSites.MANNED_KEY,true);
        for (int i=0; i<3; i++) kill(HefWarRegression.seeded(PeregriniPatrols.ALPHA_KEY));
        check(!HefAviFleet.due() && intel.getProgress() == 49, "Avi waits for 50");
        kill(HefWarRegression.seeded(PeregriniPatrols.ALPHA_KEY));
        expect(PAGASAE, cambra, 50);
        check(HefAviFleet.due() && HefSiteDefense.isAviGone(), "Avi leaves the garrison at 50");
        Guard aviGuard = new Guard();
        aviGuard.local.set(HefAviFleet.MARKER, true);
        CampaignFleetAPI avi = aviGuard.fleet(HefAviFleet.ID);
        entities.put(HefAviFleet.ID,avi);
        expect(PAGASAE, avi, 50);
        HefAviFleet.sync();
        HefAviFleet.sync();
        check(aviGuard.locked && aviGuard.focus == cambra && aviGuard.radius == 80f && aviGuard.orbits == 1
                && Misc.getDistance(aviGuard.position, cambra.getLocation()) == aviGuard.radius,
                "Avi hugs Cambra and keeps the same orbit across upkeep");
        var sleeper = entity(OdysseyExpanseSystem.PAGASAE_CRYOSLEEPER_ID, "sleeper");
        HegemonyExpeditionSites.setCryosleeperActive(true);
        check(HefWarIntel.scout(sleeper) && intel.getProgress() == 50, "one clue");
        HefWarIntel.scout(yard);
        HefWarIntel.scout(yard);
        check(intel.getProgress() == 50 && aviGuard.focus == cambra && aviGuard.locked,
                "Recon waits for both victories and Avi stays with Cambra");
        check(!HefStations.shutdown(yard), "codes required");
        HefWarIntel.onFleetDespawned(avi, FleetDespawnReason.OTHER, HefWarRegression.battle(true));
        check(!state.getBoolean(HefAviFleet.CODES), "non-combat despawn gives no codes");
        CampaignFleetAPI victor = Global.getSector().getPlayerFleet();
        BattleAPI won = mock(BattleAPI.class, (n,a) -> switch(n) {
            case "isPlayerInvolved" -> true;
            case "isOnPlayerSide" -> a[0] == victor;
            case "getNonPlayerSideSnapshot" -> List.of(avi);
            case "wasFleetDefeated" -> a[0] == avi && a[1] == victor;
            default -> null;
        });
        HefAviFleet.battle(avi,won);
        check(!state.getBoolean(HefAviFleet.CODES), "losing to Avi gives no codes");
        HefAviFleet.battle(victor,won);
        check(state.getBoolean(HefAviFleet.CODES), "Avi defeated with surviving ships gives codes");
        kill(avi);
        kill(avi);
        expect(CAMBRA, cambra, 50);
        check(!HefStations.shutdown(cambra) && HefStations.shutdown(yard) && !HefStations.shutdown(yard)
                && !HefArmadaYard.canRebuild() && !HefSiteDefense.isCambraDestroyed(), "yard offline independently of station");
        check(!PagasaeShipyard.canUse(yard), "Avi's shutdown keeps player construction locked");
        check(sleeper.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionSites.MANNED_KEY),
                "Shutting down the yard leaves the cryosleeper active");
        expect(CAMBRA, cambra, 50);
        HefStations.victory(cambra);
        expect(SUPPLY, depot, 90);
        check(HefSiteDefense.isCambraDestroyed() && !HefStations.repairing(cambra), "Cambra falls permanently after 50");
        check(!sleeper.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionSites.MANNED_KEY)
                && !HefWarIntel.scout(sleeper) && state.getBoolean(HefWarIntel.SLEEPER),
                "A direct victory puts the sleeper to sleep and preserves earlier reconnaissance");
        int savedCount = intel.getFactors().size();
        intel.readResolve();
        intel.syncCampaign(false, null);
        check(intel.getProgress() == 90 && intel.getFactors().size() == savedCount, "restoring preserves credits and history");
        depot.getMemoryWithoutUpdate().set(HefSiteDefense.DEFEATED, true);
        HefWarIntel.onDepotDestroyed(null);
        expect(PALATINE, base, 100);
        here = aztlan;
        check(!HefAztlanAmbush.isDue() && !state.getBoolean(HefWarIntel.FINAL_READY), "no ending before Palatine falls");
        here = alpha;
        int count = intel.getFactors().size();
        kill(HefWarRegression.flagged(HefRequisitionCrews.MARKER));
        check(intel.getFactors().size() == count && intel.getFactors().get(count - 1).getProgress(intel) == 10,
                "final credit clipped, no more factors");
        var wall = wall();
        state.set(MenelausTrial.WALL_FRIENDLY, true);
        check(!reportToKleon(ithaca), "cannot report a standing base");
        HefStations.victory(base);
        checkPalatineGone();
        expect(REPORT_PALATINE, ithaca, 100);
        intel.readResolve();
        intel.syncCampaign(false, null);
        expect(REPORT_PALATINE, ithaca, 100);
        HefArmadaYard.sync();
        check(!DriftingWallEncounter.occupied(wall) && !state.getBoolean(HefArmadaYard.FINAL_ASSEMBLED)
                && !reportToKleon(base), "Wall and final muster wait for report at Ithaca");
        here = ithacaSystem;
        check(!reportToKleon(ithaca, "chief_navigator_hef_quest_kleon") && !DriftingWallEncounter.occupied(wall),
                "starting the Palatine debrief does not release the reserves");
        check(reportToKleon(ithaca, "chief_navigator_hef_palatine_what_else") && !reportToKleon(ithaca)
                && DriftingWallEncounter.occupied(wall)
                && MenelausTrial.isWallFriendly(), "only one report and Labor III remains complete");
        intel.readResolve();
        intel.syncCampaign(false, null);
        expect(MUSTER, wall, 100);
        var stationDialog = mock(InteractionDialogAPI.class, (n, a) -> n.equals("getInteractionTarget") ? wall : null);
        var commandWall = new data.campaign.rulecmd.ChiefNavigatorDriftingWallCMD();
        for (String stage : List.of("friendly", "occupied", "early", "ready", "repairing")) {
            boolean matches = commandWall.execute("test", stationDialog,
                    List.of(new Misc.Token("stage", Misc.TokenType.LITERAL),
                            new Misc.Token(stage, Misc.TokenType.LITERAL)), Map.of());
            check(matches == stage.equals("occupied"), "exclusive occupied Wall interaction " + stage);
        }
        check(state.getBoolean(HefStations.PALATINE_LOST) && !PeregriniFleets.guardDeployed()
                && !HefArmadaYard.canRebuild(), "end of reserves");
        state.set(HefArmadaYard.FINAL_ASSEMBLED, true);
        MemoryAPI command = new Memory();
        command.set(OdysseyStrandedFleetsScript.HEGEMONY_MARKER, true);
        List<FleetMemberAPI> ships = new ArrayList<>();
        FleetMemberAPI template = VossCountryHomeRegression.ship(HefArmadaYard.SILENT_RAPTOR_HULL);
        FleetMemberAPI eagle = mock(FleetMemberAPI.class, (n, a) -> switch (n) {
            case "getId" -> "avi_transfer";
            case "getHullSpec" -> template.getHullSpec();
            case "getRepairTracker" -> template.getRepairTracker();
            default -> null;
        });
        ships.add(eagle);
        ships.add(VossCountryHomeRegression.ship(CountryHome.HULL_ID));
        state.set(HefArmadaYard.COUNTRY_HOME_JOINED, true);
        FleetDataAPI data = mock(FleetDataAPI.class, (n, a) -> switch (n) {
            case "getMembersListCopy" -> new ArrayList<>(ships);
            case "removeFleetMember" -> ships.remove(a[0]);
            default -> null;
        });
        PersonAPI[] commander = {null};
        LocationAPI[] location = {alpha};
        List<FleetAssignment> orders = new ArrayList<>();
        FleetAssignmentDataAPI[] current = {null};
        CampaignFleetAPI armada = mock(CampaignFleetAPI.class, (n, a) -> {
            if (n.equals("setCommander")) commander[0] = (PersonAPI) a[0];
            if (n.equals("clearAssignments")) current[0] = null;
            if (n.equals("addAssignment")) {
                check(a[1] == ithaca, "the armada's orders target FOB Ithaca");
                orders.add((FleetAssignment) a[0]);
                current[0] = mock(FleetAssignmentDataAPI.class, (m, b) -> switch (m) {
                    case "getAssignment" -> a[0];
                    case "getTarget" -> a[1];
                    default -> null;
                });
            }
            return switch (n) {
                case "getCurrentAssignment" -> current[0];
                case "getContainingLocation" -> location[0];
                case "isAlive" -> true;
                case "getId" -> OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID;
                case "getMemoryWithoutUpdate" -> command;
                case "getFleetData" -> data;
                default -> null;
            };
        });
        entities.put(OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID, armada);
        expect(VOSS, armada, 100);
        intel.buttonPressConfirmed("chief_navigator_hef_switch_target", null);
        if (!HefAztlanAmbush.enabled()) {
            here = aztlan;
            state.set(HefAztlanAmbush.BEATEN, true);
            state.set(HegemonyExpeditionQuest.DAUD_ACCESS_BOUGHT, true);
            expect(VOSS, armada, 100);
            check(!HegemonyExpeditionQuest.standDown(null), "old Aztlan flags cannot bypass the final fight");
            return;
        }
        expect(AZTLAN, chicomoztoc, 100);
        here = aztlan;
        CampaignFleetAPI ambush = HefWarRegression.flagged(HefAztlanAmbush.MARKER);
        entities.put(HefAztlanAmbush.FLEET_ID, ambush);
        expect(AMBUSH, ambush, 100);
        BattleAPI intercept = HefCommsRegression.battle(ambush);
        check(HefAztlanAmbush.isInterception(intercept)
                && !PeregriniTransverseJump.oddsFor(intercept, Global.getSector().getPlayerFleet(), 3).isPossible()
                && HefBattleReinforcements.planStrike(intercept, Global.getSector().getPlayerFleet()) == null,
                "no extra jump or strike on the Aztlan interception");
        check(!HegemonyExpeditionQuest.standDown(null), "interception required");
        HefAztlanAmbush.onFleetDespawned(ambush, FleetDespawnReason.DESTROYED_BY_BATTLE, HefWarRegression.battle(true));
        expect(FIXER, chicomoztoc, 100);
        check(!HegemonyExpeditionQuest.standDown(null), "Daud must accept the call");
        state.set(MenelausTrial.FINAL_DEBRIEF_COMPLETE, true);
        expect(DAUD, chicomoztoc, 100);
        state.unset(MenelausTrial.FINAL_DEBRIEF_COMPLETE);
        state.set(HegemonyExpeditionQuest.DAUD_ACCESS_BOUGHT, true);
        intel.buttonPressConfirmed("chief_navigator_hef_switch_target", null);
        expect(VOSS, armada, 100);
        intel.buttonPressConfirmed("chief_navigator_hef_switch_target", null);
        expect(DAUD, chicomoztoc, 100);
        check(!PagasaeShipyard.canUse(yard), "The war is still active before Daud gives the order");
        float beforeOrder = rep;
        check(HegemonyExpeditionQuest.standDown(null) && !HegemonyExpeditionQuest.standDown(null), "one order");
        check(PagasaeShipyard.canUse(yard), "Daud's order opens the yard");
        check(commander[0] != null && ships.size() == 1 && CountryHome.isCountryHome(ships.get(0))
                && roster.equals(List.of(eagle)), "Daud transfers the existing Eagle and retains Country Home");
        AviEagle.handOver(armada);
        check(roster.equals(List.of(eagle)), "no repeat award for an updated save");
        state.set("$chief_navigator_original_expedition_over_limit", true);
        check(AviColonyQuest.canRecruit(), "Daud's Eagle can be brought back from Aztlan");
        check(packages == 1 && intel.isEnding() && intel.getMapLocation(null) == null
                && state.getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED) && AviColonyQuest.canRecruit()
                && !state.getBoolean(TroyAnchorageSiege.PLANTED) && rep == beforeOrder && rep < 0,
                "arrests, Troy open, one reward and unchanged reputation");
        check(orders.equals(List.of(FleetAssignment.GO_TO_LOCATION)) && PeregriniPatrols.isOver(),
                "Daud sends the survivors to Ithaca and stops new Peregrinus patrols");
        entities.remove(armada.getId());
        inTransit = armada;
        location[0] = mock(LocationAPI.class, (n, a) -> null);
        check(HefBattleReinforcements.findArmada() == armada
                && !OdysseyStrandedFleetsScript.isHegemonyArmadaDestroyed(), "same armada in hyperspace");
        var upkeep = OdysseyStrandedFleetsScript.class.getDeclaredMethod("ensureHegemonyExpedition", MemoryAPI.class, float.class);
        upkeep.setAccessible(true);
        var script = new OdysseyStrandedFleetsScript();
        upkeep.invoke(script, state, 0f);
        CountryHome.sync();
        check(state.contains(CountryHome.PEACE_SINCE), "Country Home's clock continues en route");
        location[0] = ithacaSystem;
        upkeep.invoke(script, state, 0f);
        upkeep.invoke(script, state, 0f);
        check(orders.equals(List.of(FleetAssignment.GO_TO_LOCATION, FleetAssignment.ORBIT_PASSIVE)),
                "upkeep keeps the original fleet in orbit without restarting the assignment");
        check(!HegemonyExpeditionQuest.isHefHostile() && CountryHome.isVossAtPeace()
                && command.getBoolean(com.fs.starfarer.api.impl.campaign.ids.MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE)
                && command.getBoolean(com.fs.starfarer.api.impl.campaign.ids.MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE),
                "the order protects the player while standing remains negative");
        rep = 0f;
        new HegemonyExpeditionFaction().reportPlayerReputationChange(HegemonyExpeditionFaction.ID, -beforeOrder);
        check(rep == beforeOrder && HegemonyExpeditionQuest.isStoodDown(), "stand-down still blocks gains");
        check(!state.getBoolean(HefVictoryScene.PENDING), "Daud's order skips the combat ending");
    }

    void repairs() {
        war();
        var sleeper = entity(OdysseyExpanseSystem.PAGASAE_CRYOSLEEPER_ID, "sleeper");
        HegemonyExpeditionSites.setCryosleeperActive(true);
        HefStations.victory(cambra);
        HefStations.victory(cambra);
        check(HefStations.status(true).contains("60 days"), "Cambra countdown");
        check(sleeper.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionSites.MANNED_KEY),
                "Temporary damage leaves the sleeper active");
        check(intel.getProgress() == 25 && HefStations.repairing(cambra) && !HefSiteDefense.isCambraDestroyed()
                && HefSiteDefense.cambraOffline() && !HefStations.finish(cambra), "early Cambra victory is temporary");
        day = 59;
        HefStations.sync(cambra);
        check(HefStations.repairing(cambra) && HefStations.status(true).equals("Reconstruction in 1 day"),
                "60-day repair clock");
        day = 60;
        HefStations.sync(cambra);
        check(!HefSiteDefense.canEngage(cambra) && !HefSiteDefense.cambraOffline(),
                "An old save's repaired Cambra still requires 50 points");
        HefStations.victory(cambra);
        intel.readResolve();
        intel.syncCampaign(false,null);
        check(intel.getProgress()==25, "no fresh points on a second knockout or load");
        HefStations.victory(base);
        check(HefStations.status(false).contains("90 days") && alpha.getEntityById(base.getId()) == base,
                "Temporary defeat keeps Palatine in orbit during repairs");
        check(intel.getProgress()==50 && HefStations.repairing(base) && !HefStations.finish(base), "separate 25 from Palatine");
        check(HefStations.finish(cambra) && !HefStations.finish(cambra) && intel.getProgress()==50,
                "finish Cambra during repairs without double credit");
        check(!sleeper.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionSites.MANNED_KEY)
                && !HefWarIntel.scout(sleeper) && !state.getBoolean(HefWarIntel.SLEEPER),
                "Finishing Cambra by boarding ends the shuttle traffic");
        intel.readResolve();
        intel.syncCampaign(false,null);
        check(intel.getProgress()==50, "finishing disabled Cambra cannot pay again on reload");
        day = 150;
        HefStations.sync(base);
        HefStations.victory(base);
        check(intel.getProgress()==50 && HefStations.repairing(base), "Palatine award also once per campaign");
        HefAviFleet.recoverCodes();
        check(intel.getProgress() == 60, "Boarding and defeating Avi pay only the outstanding fleet credit");
        intel.setProgress(99);
        check(!HefArmadaYard.unlocked() && !HefArmadaYard.canRebuild(), "no Voss at 99");
        intel.setProgress(100);
        check(HefArmadaYard.unlocked(), "Voss at 100");
        check(HefStations.canFinish(base) && HefStations.finish(base) && !HefStations.finish(base)
                && state.getBoolean(HefWarIntel.FINAL_READY), "finish disabled Palatine after reaching 100");
        checkPalatineGone();
        entities.put(base.getId(), base); // Older saves left an interactable wreck in orbit.
        HefArmadaYard.sync();
        checkPalatineGone();
        day = 500;
        HefStations.sync(base);
        HefStations.sync(cambra);
        check(base.getMemoryWithoutUpdate().getBoolean(HegemonyBaseInteraction.DEFEATED)
                && HefSiteDefense.isCambraDestroyed(), "permanent victories stay won");
    }

    void crossing() {
        war();
        intel.setProgress(25);
        HefStations.victory(cambra);
        check(intel.getProgress()==50 && HefStations.canFinish(cambra), "25 to 50 preserves choice");
        check(HefStations.finish(cambra), "Board the disabled station before advancing");
        HefAviFleet.recoverCodes();
        intel.setProgress(75);
        HefStations.victory(base);
        check(intel.getProgress()==100 && HefStations.canFinish(base) && !state.getBoolean(HefWarIntel.FINAL_READY),
                "75 to 100 preserves choice");
        expect(PALATINE, base, 100);
        check(HefStations.finish(base), "destroy Palatine to trigger endgame");
        expect(REPORT_PALATINE, ithaca, 100);
        Random r = new Random(42);
        boolean escorts = true;
        for(int i=0; i<500; i++) {
            float haul=HefHaulerRouteManager.escortPoints(r), crew=HefRequisitionCrews.escortPoints(r);
            escorts &= haul>=60 && haul<=80 && crew>=40 && crew<=55;
        }
        check(escorts, "convoy and salvage combat budgets");
    }

    void earlyCambra() {
        state.set(HefCommsRelays.ENCRYPTION_BROKEN, true);
        state.set(HegemonyExpeditionQuest.TFP_DEFEATED, true);
        cambra.getMemoryWithoutUpdate().set(HefSiteDefense.DEFEATED, true);
        war();
        expect(SUPPLY, depot, 25);
        state.set(TroyAnchorageSiege.TRAP_ARMED, true);
        here = troy;
        entity(TroyAnchorageSiege.BEACON_ID, "beacon");
        expect(SUPPLY, depot, 25);
        TroyAnchorageSiege.readBeacon();
        TroyAnchorageSiege.readBeacon();
        kill(HefWarRegression.flagged(TroyAnchorageSiege.AMBUSH_MARKER));
        expect(SUPPLY, depot, 25);
        HefWarIntel.onDepotDestroyed(null);
        kill(HefWarRegression.flagged(PeregriniFleets.MARKER));
        expect(LURE, cambra, 50);
        check(!HefSiteDefense.aviAtCambra(cambra), "empty station has no Avi report");
        MemoryAPI fleet = new Memory();
        fleet.set(OdysseyStrandedFleetsScript.HEGEMONY_MARKER, true);
        CampaignFleetAPI old = mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
            case "getId" -> OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID;
            case "getMemoryWithoutUpdate" -> fleet;
            default -> null;
        });
        kill(old);
        HefWarIntel.credit(HefWarIntel.Action.ARMADA);
        expect(LURE, cambra, 50);
        HefAviFleet.recoverCodes();
        expect(SUPPLY, depot, 60);
        intel.setProgress(100);
        state.set(HefArmadaYard.FINAL_ASSEMBLED, true);
        state.set(HefAztlanAmbush.BEATEN, true);
        state.set(HegemonyExpeditionQuest.DAUD_ACCESS_BOUGHT, true);
        check(!HegemonyExpeditionQuest.standDown(null), "a destroyed final fleet cannot be arrested between updates");
        SectorEntityToken yard = entity(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID, "yard");
        yard.getMemoryWithoutUpdate().set(HegemonyExpeditionSites.MANNED_KEY, true);
        check(!PagasaeShipyard.canUse(yard), "Wait for the final victory to be recorded");
        HegemonyExpeditionQuest.sync(null);
        check(PagasaeShipyard.canUse(yard), "Defeating Voss opens the yard even without Avi's shutdown");
        HegemonyExpeditionQuest.sync(null);
        check(packages == 1 && state.getBoolean(HegemonyExpeditionQuest.DEFEATED)
                && state.getBoolean(HegemonyExpeditionQuest.VOSS_KILLED)
                && state.getBoolean(HegemonyExpeditionQuest.AVI_KILLED)
                && !AviColonyQuest.isCaptured() && intel.isEnding()
                && !state.getBoolean(HefVictoryScene.PENDING), "off-screen loss completes without a boarding scene");
    }

    void earlyWall() {
        war();
        var wall = wall();
        state.set(HefWarIntel.FINAL_READY, true);
        check(reportToKleon(ithaca) && DriftingWallEncounter.occupied(wall), "early takeover");
        DriftingWallEncounter.liberate(true);
        state.set(MenelausTrial.ACCEPTED, true);
        check(MenelausTrial.isWallFriendly() && MenelausTrial.shouldAcknowledgeEarlyWall()
                && !DriftingWallEncounter.occupied(wall), "early victory gets the normal Wall credit");
    }

    void pagasaeWon() {
        state.set(HegemonyExpeditionQuest.TFP_DEFEATED, true);
        state.set(HefAviFleet.CODES, true);
    }

    void pagasaeGate(boolean aviFirst) {
        war();
        SectorEntityToken yard = entity(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID, "yard");
        yard.getMemoryWithoutUpdate().set(HegemonyExpeditionSites.MANNED_KEY, true);
        check(HefWarIntel.addConsolePoints(49) == 49, "Approach the midpoint");
        HefWarIntel.onDepotDestroyed(null);
        expect(PAGASAE, cambra, 50);
        check(HefWarIntel.waitingAtPagasae() && intel.getFactors().get(1).getProgress(intel) == 1,
                "The first crossing stops at 50 and logs only the applied points");
        if (aviFirst) HefAviFleet.recoverCodes();
        else HefStations.victory(cambra);
        int count = intel.getFactors().size();
        intel.readResolve();
        intel.syncCampaign(false, null);
        kill(HefWarRegression.flagged(HefQShipRouteManager.MARKER));
        HefWarIntel.onDepotDestroyed(null);
        intel.setProgress(100);
        check(HefWarIntel.addConsolePoints(100) == 0 && intel.getFactors().size() == count
                && !HefArmadaYard.unlocked() && TransverseDetector.level() == 1, "One victory holds progress at 50");
        expect(aviFirst ? CAMBRA : LURE, cambra, 50);
        if (aviFirst) HefStations.victory(cambra);
        else HefAviFleet.recoverCodes();
        expect(YARD, yard, 75);
        check(!HefWarIntel.waitingAtPagasae() && TransverseDetector.level() == 2
                && HefWarIntel.Action.CAMBRA.credited() && HefWarIntel.Action.AVI.credited()
                && intel.getFactors().size() == count + 2, "Both victory awards unlock the second sensor tier");
        HefStations.victory(cambra);
        HefAviFleet.recoverCodes();
        intel.readResolve();
        intel.syncCampaign(false, null);
        expect(YARD, yard, 75);
        check(HefWarIntel.addConsolePoints(100) == 25 && HefArmadaYard.unlocked(), "Resume toward Palatine");
    }

    void savedProgress() {
        war();
        state.set(HefWarIntel.PALATINE_READY, true);
        intel.readResolve();
        intel.syncCampaign(false, null);
        expect(PAGASAE, cambra, 50);
        check(!HefArmadaYard.unlocked() && !state.getBoolean(HefWarIntel.PALATINE_READY),
                "Old 100-point saves still need both victories before Voss deploys");
        HefStations.victory(cambra);
        intel.readResolve();
        intel.syncCampaign(false, null);
        expect(LURE, cambra, 50);
        HefAviFleet.recoverCodes();
        expect(PALATINE, base, 100);
        check(HefArmadaYard.unlocked(), "Restore the saved score after the second victory");
    }

    void savedAviVictory() {
        war();
        // Reproduce an earlier build that had already paid for Avi, with Cambra still standing.
        intel.setProgress(50);
        pagasaeWon();
        HefWarIntel.credit(HefWarIntel.Action.AVI);
        state.unset(HegemonyExpeditionQuest.TFP_DEFEATED);
        intel.readResolve();
        intel.syncCampaign(false, null);
        expect(CAMBRA, cambra, 50);
        HefStations.victory(cambra);
        expect(SUPPLY, depot, 75);
        check(intel.getFactors().size() == 2, "Old Avi credit is preserved without paying her twice");
    }

    void savedFinale() {
        war();
        state.set(HefWarIntel.FINAL_READY, true);
        intel.readResolve();
        intel.syncCampaign(false, null);
        expect(REPORT_PALATINE, ithaca, 100);
        check(!HefWarIntel.waitingAtPagasae() && !HefAviFleet.due(), "A legacy finale stays open");
    }

    void stationSupport(boolean avi) {
        war();
        state.set(OdysseyExpanseSystem.ENTERED, true);
        base.getMemoryWithoutUpdate().set("$chief_navigator_hegemony_fob_restored", true);
        SectorEntityToken site = avi ? cambra : base;
        int threshold = avi ? 50 : 100;
        if (!avi) pagasaeWon();
        intel.setProgress(threshold - 1);
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n,a) -> switch(n) {
            case "getFloat" -> "battleJoinRange".equals(a[0]) ? 500f : 0f;
            case "getColor" -> java.awt.Color.WHITE;
            default -> null;
        }));
        var player = new VossCountryHomeRegression.Fleet("player", null, 1);
        player.isPlayer = true;
        player.where = alpha;
        var commander = new VossCountryHomeRegression.Fleet(avi ? HefAviFleet.ID
                : OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID, null, 1);
        commander.where = alpha;
        commander.memory.set(avi ? HefAviFleet.MARKER : OdysseyStrandedFleetsScript.HEGEMONY_MARKER, true);
        entities.put(commander.id, commander.api);
        check(HefStationSupportInteraction.stationFor(commander.api) == site, "Right station for " + commander.id);
        var battle = new com.fs.starfarer.campaign.fleet.Battle(player.api, commander.api);
        commander.location.set(300f, 100f);
        var local = site.getMemoryWithoutUpdate();
        var dialog = mock(InteractionDialogAPI.class, (n,a) -> n.equals("getInteractionTarget") ? site : null);
        var cmd = new data.campaign.rulecmd.ChiefNavigatorHegemonyCMD();
        var gate = List.of(new Misc.Token(avi ? "canEngageSite" : "canEngageBase", Misc.TokenType.LITERAL));
        check(HefSiteDefense.canEngage(depot), "Supply depots remain available");
        check(!cmd.execute("test", dialog, gate, Map.of())
                && !(avi ? HefSiteDefense.engage(dialog, Map.of()) : HegemonyBaseInteraction.engage(dialog, Map.of()))
                && HefStationSupportInteraction.joinStation(battle, commander.api, site) == null
                && !local.contains(HefSiteDefense.DEFENDERS), "No menu, direct engagement or support below " + threshold);
        check(!HefArmadaYard.unlocked() && !HefArmadaYard.canRebuild(), "Voss waits for 100");
        intel.setProgress(threshold);
        check(cmd.execute("test", dialog, gate, Map.of()) && HefArmadaYard.unlocked() == !avi,
                "Station and fleet available at " + threshold);
        var garrison = new VossCountryHomeRegression.Fleet("defenders", null, avi ? 1 : 0);
        var station = mock(FleetMemberAPI.class, (n,a) -> switch(n) {
            case "isStation" -> true;
            case "getStatus" -> mock(com.fs.starfarer.api.fleet.FleetMemberStatusAPI.class,
                    (m,b) -> m.equals("needsRepairs"));
            default -> null;
        });
        garrison.ships.add(0, station);
        local.set(HefSiteDefense.DEFENDERS, garrison.api);
        commander.location.set(551f, 100f);
        check(HefStationSupportInteraction.joinStation(battle, commander.api, site) == null, "Outside station range");
        commander.location.set(300f, 100f);
        for (String key : List.of(HefSiteDefense.DEFEATED, HefStations.REPAIRS)) {
            local.set(key, true);
            check(HefStationSupportInteraction.joinStation(battle, commander.api, site) == null, "Offline station " + key);
            local.unset(key);
        }
        if (avi) {
            state.set(HefSiteDefense.AVI_LURED, true);
            check(HefSiteDefense.aviAtCambra(site), "Old diversion saves also show Avi in orbit");
        }
        check(HefStationSupportInteraction.joinStation(battle, commander.api, site) == garrison.api, "Saved garrison joins");
        battle.takeSnapshots();
        check(battle.isStationInvolved() && battle.onSameSide(commander.api, garrison.api)
                && battle.getSnapshotSideTwo().contains(garrison.api)
                && HefBattleReinforcements.isCambraBattle(battle) == avi, "Station reinforces " + commander.id);
        check(HefStationSupportInteraction.joinStation(battle, commander.api, site) == null, "Only one station");
        garrison.battle = null;
        HefSiteDefense.finishStationSupport(site, garrison.api, false);
        check(!garrison.stationMode && cmd.execute("test", dialog, gate, Map.of()), "Leaving the preview preserves the station");
        HefSiteDefense.finishStationSupport(site, garrison.api, true);
        check(local.getExpire(HefSiteDefense.DEFENDERS) == (avi ? HefSiteDefense.DAMAGED_DEFENDER_DAYS
                        : HegemonyBaseInteraction.DAMAGED_FORTRESS_DAYS), "Damage persists for the normal repair interval");
        garrison.ships.remove(station);
        HefSiteDefense.finishStationSupport(site, garrison.api, true);
        check(!local.contains(HefSiteDefense.DEFENDERS), "Destroyed station loses its garrison");
        if (avi) {
            check(HefSiteDefense.isCambraDestroyed() && !state.getBoolean(HefAviFleet.CODES),
                    "Losing Cambra alone does not award Avi's codes");
        } else {
            checkPalatineGone();
            check(HefStations.reportPending(), "Defeating Palatine alongside Voss still opens the debrief");
        }
    }

    /** Exercise the game's actual station search, pull-in and visual panel call.
     * The headless test supplies a combined roster in place of the graphics engine. */
    void stationPreview(boolean palatine, boolean stationFirst, boolean legacy) throws Exception {
        war();
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n,a) -> switch (n) {
            case "getFloat" -> "battleJoinRange".equals(a[0]) ? 500f : 0f;
            case "getColor" -> java.awt.Color.WHITE;
            default -> null;
        }));
        List<CampaignFleetAPI> fleets = new ArrayList<>();
        here = mock(StarSystemAPI.class, (n,a) -> switch(n) {
            case "getFleets" -> fleets;
            case "getCustomEntitiesWithTag" -> List.of();
            case "getEntityById" -> entities.get(a[0]);
            case "addEntity" -> {
                CampaignFleetAPI added = (CampaignFleetAPI) a[0];
                entities.put(added.getId(), added);
                fleets.add(added);
                yield null;
            }
            case "removeEntity" -> {
                entities.remove(((SectorEntityToken)a[0]).getId());
                fleets.remove(a[0]);
                yield null;
            }
            default -> null;
        });
        int threshold = palatine ? 100 : 50;
        if (palatine) pagasaeWon();
        state.set(OdysseyExpanseSystem.ENTERED, true);
        var local = (palatine ? base : cambra).getMemoryWithoutUpdate();
        if (palatine) local.set("$chief_navigator_hegemony_fob_restored", true);
        var site = mock(CustomCampaignEntityAPI.class, (n,a) -> switch(n) {
            case "getId" -> palatine ? OdysseyExpanseSystem.HEGEMONY_FOB_ID : HefSiteDefense.CAMBRA_ID;
            case "getCustomEntityType" -> palatine ? VossCountryHomeRegression.fobType() : "station";
            case "getContainingLocation" -> here;
            case "getMemoryWithoutUpdate" -> local;
            case "getLocation" -> new Vector2f(50, 100);
            default -> null;
        });
        entities.put(site.getId(), site);
        String factionId = palatine ? HegemonyExpeditionFaction.ID : PeregriniFleets.TEMPLATE_FACTION;
        var faction = mock(FactionAPI.class, (n,a) -> n.equals("getId") ? factionId : null);
        var guard = new VossCountryHomeRegression.Fleet(palatine
                ? OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID : HefAviFleet.ID, faction, 1);
        guard.memory.set(palatine ? OdysseyStrandedFleetsScript.HEGEMONY_MARKER : HefAviFleet.MARKER, true);
        guard.location.set(175f, 100f);
        guard.where = here;
        entities.put(guard.id, guard.api);
        var garrison = new VossCountryHomeRegression.Fleet("defenders", faction, palatine ? 0 : 1);
        garrison.where = here;
        FleetMemberAPI core = mock(FleetMemberAPI.class, (n,a) -> switch(n) {
            case "isStation" -> true;
            case "getRepairTracker" -> mock(com.fs.starfarer.api.fleet.RepairTrackerAPI.class,
                    (m,b) -> m.equals("getMaxCR") ? 1f : null);
            default -> null;
        });
        if (palatine && !legacy) {
            Global.setFactory(mock(com.fs.starfarer.api.FactoryAPI.class, (n,a) -> switch(n) {
                case "createEmptyFleet" -> {
                    check(HegemonyExpeditionFaction.ID.equals(a[0]), "Palatine belongs to the HEF");
                    yield garrison.api;
                }
                case "createFleetMember" -> {
                    check("station3_Standard".equals(a[1]), "Palatine creates a star fortress");
                    yield core;
                }
                default -> null;
            }));
        } else {
            garrison.ships.add(0, core);
            local.set(HefSiteDefense.DEFENDERS, garrison.api, palatine ? 4f : 0f);
        }
        intel.setProgress(threshold - 1);
        HefStationGarrison.sync(site);
        check(fleets.isEmpty() && HefStationGarrison.nearbyGuard(site) == null, "No station support below " + threshold);
        intel.setProgress(threshold);
        if (legacy && !palatine) state.set(HefSiteDefense.AVI_LURED, true);
        if (palatine) HefArmadaYard.sync();
        else HefStationGarrison.sync(site);
        check(fleets.size() == 1, "Upkeep registers " + site.getId());
        HefStationGarrison.sync(site);
        Global.setFactory(null);
        float expiry = local.getExpire(HefSiteDefense.DEFENDERS);
        check(legacy && palatine ? expiry == 4f : expiry < 0f, "Upkeep preserves repair timers and healthy stations");
        var support = Misc.getNearestStationInSupportRange(guard.api);
        check(support != null && support.one == null && support.two == garrison.api
                && local.getFleet(HefSiteDefense.DEFENDERS) == support.two && fleets.size() == 1,
                "Vanilla finds one live non-market station supporting " + guard.id);
        fleets.add(guard.api);
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        CampaignFleetAPI target = stationFirst ? garrison.api : guard.api;
        var combined = new VossCountryHomeRegression.Fleet("combined", faction, 0);
        var battle = new com.fs.starfarer.campaign.fleet.Battle(player, target) {
            @Override public void genCombined() {
                combined.ships.clear();
                for (var fleet : getNonPlayerSide()) combined.ships.addAll(fleet.getFleetData().getMembersListCopy());
            }
            @Override public CampaignFleetAPI getNonPlayerCombined() { return combined.api; }
            @Override public CampaignFleetAPI getPlayerCombined() { return player; }
        };
        var config = new com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.FIDConfig();
        config.showPullInText = false;
        config.pullInStations = config.pullInEnemies = !stationFirst;
        Global.setFactory(mock(com.fs.starfarer.api.FactoryAPI.class, (n,a) -> null));
        var plugin = new HefStationSupportInteraction(config, stationFirst ? site : null);
        Global.setFactory(null);
        List<List<FleetMemberAPI>> previews = new ArrayList<>();
        var visual = mock(VisualPanelAPI.class, (n,a) -> {
            if (n.equals("showFleetInfo")) previews.add(((CampaignFleetAPI)a[3]).getFleetData().getMembersListCopy());
            return null;
        });
        var ui = mock(InteractionDialogAPI.class, (n,a) -> n.equals("getInteractionTarget") ? target : null);
        for (var entry : Map.of("dialog", ui, "visual", visual, "otherFleet", target, "playerFleet", player).entrySet()) {
            var field = com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.class.getDeclaredField(entry.getKey());
            field.setAccessible(true);
            field.set(plugin, entry.getValue());
        }
        ((com.fs.starfarer.api.impl.campaign.FleetEncounterContext)plugin.getContext()).setBattle(battle);
        plugin.pullInNearbyFleets();
        check(previews.size() == 1 && previews.get(0).containsAll(guard.ships)
                && Collections.frequency(previews.get(0), core) == 1
                && battle.getNonPlayerSideSnapshot().containsAll(List.of(guard.api, garrison.api))
                && HefBattleReinforcements.isAlwaysReinforced(battle) == !palatine,
                "Preview and snapshot contain the station and " + guard.id);
        garrison.battle = null;
        guard.battle = null;
        HefSiteDefense.finishStationSupport(site, garrison.api, false);
        check(garrison.stationMode && local.getFleet(HefSiteDefense.DEFENDERS) == garrison.api,
                "Backing out keeps the live station");
        if (palatine) {
            guard.ships.clear();
            HefStationGarrison.sync(site);
            check(fleets.contains(garrison.api) && HegemonyBaseInteraction.canEngage(site)
                    && !HefStations.reportPending(), "Losing the armada alone leaves Palatine standing");
            guard.ships.add(guard.flagship);
        }
        garrison.ships.remove(core);
        if (palatine && stationFirst) {
            garrison.battle = battle;
            HefStations.victory(site);
            check(fleets.contains(garrison.api), "Retirement waits for battle cleanup");
            garrison.battle = null;
            HefStationGarrison.retirePalatine(here);
        } else {
            HefStationGarrison.sync(site);
        }
        check(!fleets.contains(garrison.api) && !local.contains(HefSiteDefense.DEFENDERS),
                "A defeated garrison leaves the campaign");
        if (palatine) {
            check(!entities.containsKey(site.getId()) && HefStations.reportPending()
                    && !HefStationGarrison.canSupport(site, guard.api), "Palatine falls even if Voss survives");
        } else {
            check(HefSiteDefense.isCambraDestroyed(), "Surviving escorts cannot bring Cambra back");
        }
    }

    void wallSupport() {
        war();
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n,a) -> switch(n) {
            case "getFloat" -> "battleJoinRange".equals(a[0]) ? 500f : 0f;
            case "getColor" -> java.awt.Color.WHITE;
            default -> null;
        }));
        var wall = wall();
        var guard = new Guard();
        var fleet = guard.fleet(OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID);
        OdysseyStrandedFleetsScript.guardStation(fleet, base, "Palatine");
        check(guard.locked && guard.focus == base && guard.radius == 80f, "Voss hugs Palatine");
        DriftingWallEncounter.occupy();
        OdysseyStrandedFleetsScript.guardStation(fleet, wall, "Wall");
        OdysseyStrandedFleetsScript.guardStation(fleet, wall, "Wall");
        check(guard.orbits == 2 && guard.focus == wall && guard.locked && guard.radius == 80f
                && Misc.getDistance(guard.position, wall.getLocation()) == guard.radius,
                "Voss immediately hugs the Wall and stays in orbit");
        var battle = mock(BattleAPI.class, (n,a) -> n.equals("getNonPlayerSide") ? List.of(fleet) : null);
        var armor = mock(ArmorGridAPI.class, (n,a) -> n.equals("getGrid") ? new float[0][0] : null);
        var stats = mock(MutableShipStatsAPI.class, (n,a) -> switch(n) {
            case "getSightRadiusMod" -> new StatBonus();
            default -> new MutableStat(1f);
        });
        var reactor = mock(ShipAPI.class, (n,a) -> switch(n) {
            case "getHullSpec" -> VossCountryHomeRegression.ship(DriftingWallEncounter.REACTOR_HULL_ID).getHullSpec();
            case "getAllWeapons" -> List.of();
            case "isAlive" -> false;
            default -> null;
        });
        var station = mock(ShipAPI.class, (n,a) -> switch(n) {
            case "getHullSpec" -> VossCountryHomeRegression.ship(DriftingWallEncounter.BASE_HULL_ID).getHullSpec();
            case "getMutableStats" -> stats;
            case "getArmorGrid" -> armor;
            case "getWeaponGroupsCopy", "getAllWeapons" -> List.of();
            case "getChildModulesCopy" -> List.of(reactor);
            case "getLocation", "getVelocity" -> new Vector2f();
            case "getFluxTracker" -> mock(FluxTrackerAPI.class, (m,b) -> null);
            default -> null;
        });
        int[] spawned = {0}, removed = {0};
        var manager = mock(CombatFleetManagerAPI.class, (n,a) -> {
            if (n.equals("spawnShipOrWing")) {
                check(DriftingWallEncounter.BASE_VARIANT_ID.equals(a[0]), "arm the real Wall variant");
                spawned[0]++;
                return station;
            }
            if (n.equals("removeDeployed") && a[0] == station && (boolean)a[1]) removed[0]++;
            return null;
        });
        List<EveryFrameCombatPlugin> plugins = new ArrayList<>();
        var engine = mock(CombatEngineAPI.class, (n,a) -> switch(n) {
            case "addPlugin" -> plugins.add((EveryFrameCombatPlugin)a[0]);
            case "removePlugin" -> plugins.remove(a[0]);
            case "getShips" -> List.of(station);
            case "getFleetManager" -> a[0] == FleetSide.ENEMY ? manager : null;
            case "endCombat" -> throw new AssertionError("disabling support cannot defeat Voss");
            default -> null;
        });
        DriftingWallBattleCreationPlugin.reinforceVoss(engine, battle);
        check(HegemonyExpeditionInteraction.deployAll(fleet), "Earlier encounters retain their deployment rules");
        state.set(HefArmadaYard.FINAL_ASSEMBLED, true);
        check(!HegemonyExpeditionInteraction.deployAll(fleet), "Final muster keeps civilian ships in reserve");
        guard.position.x += 1000f;
        DriftingWallBattleCreationPlugin.reinforceVoss(engine, battle);
        check(plugins.isEmpty(), "no reinforcement before muster or out of range");
        guard.position.x -= 1000f;
        DriftingWallBattleCreationPlugin.reinforceVoss(engine, battle);
        check(plugins.size() == 1, "occupied Wall reinforces Voss");
        plugins.get(0).advance(0f, List.of());
        check(spawned[0] == 0, "wait for deployment");
        plugins.get(0).advance(0.1f, List.of());
        DriftingWallBattleCreationPlugin.reinforceVoss(engine, battle);
        check(spawned[0] == 1 && removed[0] == 1 && plugins.isEmpty(),
                "reactor loss removes the station and prevents repeat deployments");
    }

    static void carrierWreck() throws Exception {
        var f = new SinniGiantAmbushRegression.Fixture();
        var before = new ArrayList<>(List.of(VossCountryHomeRegression.ship(CountryHome.HULL_ID)));
        var after = new ArrayList<>(before);
        var data = mock(FleetDataAPI.class, (n,a) -> switch(n) {
            case "getSnapshot" -> before;
            case "getMembersListCopy" -> new ArrayList<>(after);
            default -> null;
        });
        var fleet = mock(CampaignFleetAPI.class, (n,a) -> switch(n) {
            case "getId" -> OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID;
            case "getFleetData" -> data;
            default -> null;
        });
        var battle = mock(BattleAPI.class, (n,a) -> n.equals("getNonPlayerSideSnapshot") ? List.of(fleet) : null);
        CountryHome.onBattle(battle);
        check(f.wrecks.isEmpty(), "a surviving Country Home drops nothing");
        after.clear();
        CountryHome.onBattle(battle);
        CountryHome.onBattle(battle);
        check(f.wrecks.size() == 1, "exactly one Country Home wreck");
        var wreck = f.wrecks.get(0);
        var recovery = (ShipRecoverySpecialData)Misc.getSalvageSpecial(wreck.api);
        check(CountryHome.WRECK_ID.equals(wreck.id) && recovery.ships.size() == 1
                && CountryHome.VARIANT_ID.equals(recovery.ships.get(0).variantId)
                && CountryHome.SHIP_NAME.equals(recovery.ships.get(0).shipName)
                && !Boolean.TRUE.equals(recovery.storyPointRecovery), "direct vanilla recovery");
        check(Files.readAllLines(Path.of("data/hulls/ship_data.csv")).stream()
                .anyMatch(row -> row.startsWith("Country Home,") && !row.contains("UNBOARDABLE")),
                "the clean variant is boardable");
    }

    static void oldVictoryWreck() throws Exception {
        var f = new SinniGiantAmbushRegression.Fixture();
        var marker = new Memory();
        marker.set(DriftingWallEncounter.MARKER, true);
        var wall = mock(CustomCampaignEntityAPI.class, (n,a) -> switch(n) {
            case "getId" -> DriftingWallEncounter.FLEET_ID;
            case "getCustomEntityType" -> "chief_navigator_drifting_wall_station";
            case "getContainingLocation" -> f.system;
            case "getMemoryWithoutUpdate" -> marker;
            case "getLocation" -> new Vector2f(200f, 100f);
            default -> null;
        });
        var alpha = HefCommsRegression.system(OdysseyExpanseSystem.SYSTEM_ID);
        HefCommsRegression.entities.clear();
        HefCommsRegression.entities.put(DriftingWallEncounter.FLEET_ID, wall);
        var memory = new Memory();
        var old = Global.getSector();
        Global.setSector(mock(SectorAPI.class, (n,a) -> switch(n) {
            case "getMemoryWithoutUpdate" -> memory;
            case "getStarSystems" -> List.of(alpha);
            case "getPlayerFleet" -> f.player;
            case "getFaction" -> old.getFaction((String)a[0]);
            default -> null;
        }));
        memory.set(HefArmadaYard.COUNTRY_HOME_JOINED, true);
        CountryHome.sync();
        check(f.wrecks.isEmpty(), "no wreck for an active armada");
        memory.set(HegemonyExpeditionQuest.DEFEATED, true);
        CountryHome.sync();
        CountryHome.sync();
        check(f.wrecks.size() == 1 && f.wrecks.get(0).fixed.x == 320f && f.wrecks.get(0).fixed.y == 100f,
                "an old victory gains one wreck beside the Wall");
    }

    enum FinalResult { EMPTY, TANKERS, PURSUIT }

    void combatEnding(boolean oldPenalty, FinalResult result) throws Exception {
        war();
        HegemonyExpeditionFaction listener = new HegemonyExpeditionFaction();
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        var remaining = new ArrayList<FleetMemberAPI>();
        var ships = mock(FleetDataAPI.class, (n,a) -> n.equals("getMembersListCopy") ? new ArrayList<>(remaining) : null);
        MemoryAPI armadaMemory = new Memory();
        armadaMemory.set(OdysseyStrandedFleetsScript.HEGEMONY_MARKER, true);
        boolean[] retired = {false};
        CampaignFleetAPI armada = mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
            case "getId" -> OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID;
            case "getMemoryWithoutUpdate" -> armadaMemory;
            case "getFleetData" -> ships;
            case "isAlive" -> true;
            case "isEmpty" -> remaining.isEmpty();
            case "despawn" -> retired[0] = a[0] == FleetDespawnReason.OTHER;
            default -> null;
        });
        List<CampaignFleetAPI> enemies = new ArrayList<>(List.of(armada));
        BattleAPI battle = mock(BattleAPI.class, (n, a) -> switch (n) {
            case "isPlayerInvolved", "isPlayerInvolvedAtStart" -> true;
            case "isOnPlayerSide" -> a[0] == player;
            case "getNonPlayerSideSnapshot" -> enemies;
            default -> null;
        });
        listener.reportBattleOccurred(player, battle);
        check(HegemonyExpeditionQuest.isActive(), "the earlier armada has the same id");
        var wall = wall();
        state.set(MenelausTrial.WALL_FRIENDLY, true);
        state.set(HefWarIntel.FINAL_READY, true);
        check(reportToKleon(ithaca) && DriftingWallEncounter.occupied(wall), "Kleon triggers takeover");
        state.set(HefArmadaYard.FINAL_ASSEMBLED, true);
        roster.add(mock(FleetMemberAPI.class, (n,a) -> n.equals("getId") ? "original" : null));
        if (oldPenalty) {
            state.set("$chief_navigator_original_expedition_ships", Set.of("original"));
            state.set("$chief_navigator_original_expedition_broken_v1", true);
            state.set("$chief_navigator_original_expedition_over_limit", true);
        }
        roster.add(mock(FleetMemberAPI.class, (n,a) -> n.equals("getId") ? "Ithaca Onslaught" : null));
        roster.add(mock(FleetMemberAPI.class, (n,a) -> n.equals("getId") ? "outside tanker" : null));
        List<String> warnings = new ArrayList<>();
        var panel = mock(com.fs.starfarer.api.campaign.TextPanelAPI.class, (n,a) -> {
            if (n.equals("addPara") && SinniBarEvent.getOptionColor().equals(a[1])) warnings.add((String)a[0]);
            return null;
        });
        var encounter = mock(com.fs.starfarer.api.campaign.InteractionDialogAPI.class, (n,a) -> switch(n) {
            case "getInteractionTarget" -> armada;
            case "getTextPanel" -> panel;
            default -> null;
        });
        listener.reportShownInteractionDialog(encounter);
        check(warnings.isEmpty(), "no expedition warning, including on a penalized save");
        playerBattle = battle;
        dialog = true;
        listener.reportPlayerReputationChange(HegemonyExpeditionFaction.ID, -0.1f);
        check(HegemonyExpeditionQuest.isActive(), "reputation updates cannot preempt battle results");
        listener.reportBattleOccurred(armada, battle);
        listener.reportBattleOccurred(null, battle);
        enemies.clear();
        listener.reportBattleOccurred(player, battle);
        enemies.add(armada);
        var warship = mock(FleetMemberAPI.class, (n,a) -> n.equals("getHullId") ? "legion" : null);
        remaining.add(warship);
        for (int i = 0; i < 2; i++) remaining.add(mock(FleetMemberAPI.class, (n,a) -> switch(n) {
            case "getHullId" -> "prometheus";
            case "isCivilian" -> true;
            default -> null;
        }));
        listener.reportBattleOccurred(player, battle);
        check(packages == 0 && !state.getBoolean(HefVictoryScene.PENDING)
                && HegemonyExpeditionQuest.isActive(), "require a player victory that finishes the final armada");
        remaining.remove(warship);
        listener.reportBattleOccurred(armada, battle);
        listener.reportFleetDespawned(armada, FleetDespawnReason.OTHER, battle);
        check(packages == 0, "A lost battle or scripted fleet removal cannot trigger surrender");
        if (result != FinalResult.TANKERS) remaining.clear();
        if (result == FinalResult.PURSUIT) {
            listener.reportFleetDespawned(armada, FleetDespawnReason.DESTROYED_BY_BATTLE, battle);
        } else {
            listener.reportBattleOccurred(player, battle);
        }
        check(packages == 1 && state.getBoolean(HefVictoryScene.PENDING), "Victory immediately after " + result);
        listener.reportBattleOccurred(player, battle);
        HegemonyExpeditionQuest.surrenderFinalArmada(armada);
        HegemonyExpeditionQuest.sync(null);
        check(!DriftingWallEncounter.occupied(wall) && MenelausTrial.isWallFriendly()
                && !wall.getMemoryWithoutUpdate().getBoolean(com.fs.starfarer.api.impl.campaign.ids.MemFlags.MEMORY_KEY_MAKE_HOSTILE),
                "victory restores the friendly Wall");
        check(packages == 1 && state.getBoolean(HegemonyExpeditionQuest.DEFEATED)
                && !state.getBoolean(HegemonyExpeditionQuest.VOSS_KILLED)
                && state.getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED)
                && !state.getBoolean(HegemonyExpeditionQuest.AVI_KILLED)
                && AviColonyQuest.isCaptured() && AviColonyQuest.canRecruit() && intel.isEnding(),
                "both surrender, Avi is recruitable and the package is awarded once");
        List<String> report = new ArrayList<>();
        intel.createSmallDescription(mock(TooltipMakerAPI.class, (n, a) -> {
            if (n.equals("addPara")) report.add((String) a[0]);
            return null;
        }), 450f, 500f);
        check(report.get(0).contains("Voss and Commodore Muratani surrendered"),
                "the completed Intel reflects both surrenders");
        check(state.getBoolean(HefVictoryScene.PENDING) && scripts.size() == 1, "queue the combat ending once");
        scripts.clear();
        HefVictoryScene.install();
        HefVictoryScene.install();
        check(scripts.size() == 1, "restore a pending victory after a save");
        var scene = scripts.get(0);
        scene.advance(0);
        playerBattle = null;
        scene.advance(0);
        check(sceneAttempts == 0 && scene.runWhilePaused(), "wait for battle and recovery");
        dialog = false;
        scene.advance(0);
        check(sceneAttempts == 1 && !scene.isDone(), "retry if the UI refuses the dialog");
        allowScene = true;
        scene.advance(0);
        scene.advance(0);
        check(sceneAttempts == 2 && scene.isDone(), "show once");
        if (result == FinalResult.TANKERS) {
            entities.put(armada.getId(), armada);
            var upkeep = OdysseyStrandedFleetsScript.class.getDeclaredMethod("ensureHegemonyExpedition", MemoryAPI.class, float.class);
            upkeep.setAccessible(true);
            upkeep.invoke(new OdysseyStrandedFleetsScript(), state, 0f);
            check(retired[0], "Surrendered Prometheus tankers leave after recovery");
        }
        state.unset(HefVictoryScene.PENDING);
        scripts.clear();
        HefVictoryScene.install();
        listener.reportBattleOccurred(player, battle);
        check(scripts.isEmpty() && packages == 1, "no replay or duplicate reward after Continue");
    }

    static void rules() throws Exception {
        var rows = DialoguePortraitCoverageRegression.readRules(Files.readString(Path.of("data/campaign/rules.csv")));
        String pending = "$global." + HefVictoryScene.PENDING.substring(1);
        check(rows.get("chiefNavigatorHefDefeatedCombat").get(1).equals(HefVictoryScene.TRIGGER)
                && rows.get("chiefNavigatorHefDefeatedCombat").get(2).equals(pending)
                && rows.get("chiefNavigatorHefVictoryEnd").get(3).equals("unset " + pending + "\nDismissDialog"),
                "only the final Continue clears the pending scene");
        check(!rows.containsKey("chiefNavigatorHegemonyBaseRuin"), "No wreck interaction after Palatine falls");
        for (String page : List.of("HegemonyBaseHostile", "HefDepot", "HefCambraManned", "HefCambraMannedAvi")) {
            var row = rows.get("chiefNavigator" + page);
            check(row.get(4).contains("dominates the orbit") && !row.get(4).contains("TODO")
                    && (page.equals("HefDepot") ? row.get(5).contains("Engage the ") : row.get(3).contains("FireAll ")),
                    "Station combat menu " + page);
        }
        for (var row : rows.values()) {
            if (row.get(5).contains(":chief_navigator_hegemony_base_engage:")) {
                check(row.get(2).equals("ChiefNavigatorHegemonyCMD canEngageBase"), "Palatine gate " + row.get(0));
            }
            if (row.get(5).contains(":chief_navigator_hef_site_engage:") && !row.get(0).equals("chiefNavigatorHefDepot")) {
                check(row.get(2).equals("ChiefNavigatorHegemonyCMD canEngageSite"), "Cambra gate " + row.get(0));
            }
        }
        check(rows.values().stream().filter(r -> r.get(1).equals("ChiefNavigatorHefCambraBattleOptions"))
                .map(r -> r.get(5)).sorted().toList().equals(List.of(
                        "100:chief_navigator_hef_site_leave:Leave.",
                        "10:chief_navigator_hef_site_engage:Engage the battlestation and its defenders.")),
                "Cambra offers only the gated engagement and Leave");
        check(rows.get("chiefNavigatorHegemonyBaseOptionLeave").get(2).equals("!ChiefNavigatorHegemonyCMD canEngageBase")
                && rows.get("chiefNavigatorHegemonyBaseOptionLeave").get(5).contains(":defaultLeave:"),
                "Players short of cargo can leave before the fortress unlocks");
        check(rows.get("chiefNavigatorHefQuestKleonReportPalatine").get(3).isBlank()
                && rows.get("chiefNavigatorHefPalatineEnd").get(3).equals("ChiefNavigatorHefQuestCMD reportPalatine\nFireAll PopulateOptions")
                && rows.get("chiefNavigatorHefReportPalatineOption").get(2).contains("objective REPORT_PALATINE")
                && rows.get("chiefNavigatorHefQuestKleonOption").get(2).contains("!ChiefNavigatorHefQuestCMD objective REPORT_PALATINE")
                && rows.get("chiefNavigatorWallHefOccupation").get(2).contains("stage occupied"),
                "Kleon's report and the occupied Wall are wired to rules");
        String recruit = "ChiefNavigatorAviCMD canRecruit";
        check(rows.get("chiefNavigatorHefAviAmused").get(2).equals(recruit)
                && rows.get("chiefNavigatorHefAviResigned").get(2).equals("!" + recruit)
                && rows.get("chiefNavigatorMurataniTalkToAviYes").get(2).equals(recruit)
                && rows.get("chiefNavigatorMurataniOffer0").get(2).equals(recruit),
                "Avi's reaction uses the same condition as the Ithaca offer");
        var kleon = rows.get("chiefNavigatorHefQuestKleon");
        check(kleon.get(4).equals("\"Put them down.\"")
                && kleon.get(2).contains("!ChiefNavigatorHefQuestCMD objective REPORT_PALATINE")
                && rows.values().stream().filter(r -> r.get(2).contains("$option == chief_navigator_hef_quest_kleon")).count() == 2,
                "one ordinary answer and a separate Palatine debrief");
        for (String id : List.of("chiefNavigatorHefFixerBarAdd", "chiefNavigatorHefQuestDaud",
                "chiefNavigatorHefQuestDaudGreeting", "chiefNavigatorHefQuestDaudGreetingBought")) {
            check(rows.get(id).get(2).contains("ChiefNavigatorHefQuestCMD standDownReady"), "gate " + id);
        }
    }

    public static void main(String[] args) throws Exception {
        new HefCampaignRegression(false);
        new HefCampaignRegression().storedCountryHome();
        new HefCampaignRegression().recoveredCountryHome(false);
        new HefCampaignRegression().recoveredCountryHome(true);
        new HefCampaignRegression().retireStores();
        new HefCampaignRegression().campaign();
        new HefCampaignRegression().pagasaeGate(true);
        new HefCampaignRegression().pagasaeGate(false);
        new HefCampaignRegression().savedProgress();
        new HefCampaignRegression().savedAviVictory();
        new HefCampaignRegression().savedFinale();
        new HefCampaignRegression().earlyCambra();
        new HefCampaignRegression().earlyWall();
        new HefCampaignRegression().stationSupport(true);
        new HefCampaignRegression().stationSupport(false);
        for (boolean palatine : List.of(false, true)) {
            new HefCampaignRegression().stationPreview(palatine, false, false);
            new HefCampaignRegression().stationPreview(palatine, false, true);
            new HefCampaignRegression().stationPreview(palatine, true, false);
        }
        new HefCampaignRegression().wallSupport();
        carrierWreck();
        oldVictoryWreck();
        new HefCampaignRegression().combatEnding(false, FinalResult.EMPTY);
        new HefCampaignRegression().combatEnding(true, FinalResult.TANKERS);
        new HefCampaignRegression().combatEnding(false, FinalResult.PURSUIT);
        new HefCampaignRegression().repairs();
        new HefCampaignRegression().crossing();
        rules();
        System.out.println("PASS HefCampaignRegression (" + checks + " checks)");
    }
}
