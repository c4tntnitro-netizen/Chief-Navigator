package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.comm.IntelManagerAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.loading.HullModSpecAPI;
import com.fs.starfarer.campaign.fleet.Battle;
import com.fs.starfarer.campaign.rules.Memory;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.lwjgl.util.vector.Vector2f;
import sun.misc.Unsafe;

/**
 * December 16, 2026: Voss's armada regenerates while Cambra Peregrini stands, smaller for
 * every depot; Country Home goes rogue only after Daud orders peace. Voss's trust route
 * is suspended. Memory and side-picking are the game's own classes.
 */
public final class VossCountryHomeRegression {
    static int checks;
    static final MemoryAPI sector = new Memory();
    static final Map<String, Fleet> entities = new LinkedHashMap<>();
    static final List<IntelInfoPlugin> intel = new ArrayList<>();
    static final List<String> messages = new ArrayList<>();
    static final List<StarSystemAPI> systems = new ArrayList<>();
    static final MemoryAPI cambraMemory = new Memory();
    static float day, hefRelation;
    static int added;
    static Fleet player;
    static FactionAPI hef;

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    static <T> T mock(Class<T> type, HefBattleEventRegression.Call call) {
        return HefBattleEventRegression.mock(type, call);
    }

    static FactionAPI faction(String id) {
        return mock(FactionAPI.class, (n, a) -> {
            switch (n) {
                case "getId": return id;
                case "isPlayerFaction": return Factions.PLAYER.equals(id);
                case "getRelationship": return HegemonyExpeditionFaction.ID.equals(id) ? hefRelation : 0f;
                case "isHostileTo": return HegemonyExpeditionFaction.ID.equals(id) ? (Object) (hefRelation <= -0.5f) : false;
            }
            return null;
        });
    }

    static FleetMemberAPI ship(String hull) {
        ShipHullSpecAPI spec = mock(ShipHullSpecAPI.class, (n, a) ->
                n.equals("getBaseHullId") || n.equals("getHullId") ? hull : null);
        RepairTrackerAPI tracker = mock(RepairTrackerAPI.class, (n, a) -> null);
        String[] shipName = {null};
        return mock(FleetMemberAPI.class, (n, a) -> {
            if (n.equals("setShipName")) shipName[0] = (String) a[0];
            if (n.equals("getShipName")) return shipName[0];
            return n.equals("getHullSpec") ? spec : n.equals("getRepairTracker") ? tracker : null;
        });
    }

    static final class Fleet {
        final MemoryAPI memory = new Memory();
        final List<FleetMemberAPI> ships = new ArrayList<>();
        final Vector2f location = new Vector2f();
        String id;
        FactionAPI faction;
        boolean isPlayer;
        boolean stationMode;
        LocationAPI where;
        BattleAPI battle;
        FleetMemberAPI flagship;
        final CampaignFleetAPI api;

        Fleet(String id, FactionAPI faction, int count) {
            this.id = id;
            this.faction = faction;
            for (int i = 0; i < count; i++) ships.add(ship("enforcer"));
            if (count > 0) flagship = ships.get(0);
            FleetDataAPI data = mock(FleetDataAPI.class, (n, a) -> {
                switch (n) {
                    case "getMembersListCopy": case "getSnapshot": return new ArrayList<>(ships);
                    case "addFleetMember": ships.add((FleetMemberAPI) a[0]); break;
                    case "removeFleetMember": ships.remove(a[0]); break;
                }
                return null;
            });
            api = mock(CampaignFleetAPI.class, (n, a) -> {
                switch (n) {
                    case "getId": return this.id;
                    case "setId": this.id = (String) a[0]; entities.put(this.id, this); break;
                    case "getFaction": return this.faction;
                    case "getMemoryWithoutUpdate": return memory;
                    case "getFleetData": return data;
                    case "getFlagship": return flagship;
                    case "isAlive": return true;
                    case "isEmpty": return ships.isEmpty();
                    case "isPlayerFleet": return isPlayer;
                    case "getAbilities": return Map.of();
                    case "setBattle": battle = (BattleAPI) a[0]; break;
                    case "getBattle": return battle;
                    case "isStationMode": return stationMode;
                    case "setStationMode": stationMode = Boolean.TRUE.equals(a[0]); break;
                    case "getLocation": return location;
                    case "setLocation": location.set((Float) a[0], (Float) a[1]); break;
                    case "getContainingLocation": return where;
                    case "isFriendlyTo": return false;
                    // Vanilla: the flags decide for the player, then the faction.
                    case "isHostileTo":
                        if (memory.getBoolean(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE)
                                && memory.getBoolean(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE)) return false;
                        return memory.getBoolean(MemFlags.MEMORY_KEY_MAKE_HOSTILE);
                }
                return null;
            });
        }
    }

    static StarSystemAPI system(String id, MemoryAPI memory, SectorEntityToken fob) {
        memory.set(HefCommsRegression.authoredMarker(), true);
        return mock(StarSystemAPI.class, (n, a) -> {
            switch (n) {
                case "getId": case "getOptionalUniqueId": return id;
                case "getMemoryWithoutUpdate": return memory;
                case "getEntityById":
                    if (fob != null && OdysseyExpanseSystem.HEGEMONY_FOB_ID.equals(a[0])) return fob;
                    if (fob == null && HefSiteDefense.CAMBRA_ID.equals(a[0])) return cambra;
                    Fleet found = fob == null ? null : entities.get(a[0]);
                    return found == null ? null : found.api;
                case "getFleets": return fleetsHere();
                case "addEntity": added++; break;
                case "removeEntity": entities.values().removeIf(f -> f.api == a[0]); break;
            }
            return null;
        });
    }

    static SectorEntityToken cambra = mock(SectorEntityToken.class, (n, a) ->
            n.equals("getMemoryWithoutUpdate") ? cambraMemory : null);

    static List<CampaignFleetAPI> fleetsHere() {
        List<CampaignFleetAPI> result = new ArrayList<>();
        for (Fleet f : entities.values()) result.add(f.api);
        return result;
    }

    static Fleet armada() {
        return entities.get(OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID);
    }

    static FleetMemberAPI countryHome() {
        return CountryHome.findIn(armada() == null ? null : armada().api);
    }

    public static void main(String[] args) throws Exception {
        HefCommsRegression.installSettings();
        hef = faction(HegemonyExpeditionFaction.ID);
        player = new Fleet("player", faction(Factions.PLAYER), 1);
        player.isPlayer = true;
        MemoryAPI fobMemory = new Memory();
        SectorEntityToken fob = mock(CustomCampaignEntityAPI.class, (n, a) -> n.equals("getLocation") ? new Vector2f()
                : n.equals("getMemoryWithoutUpdate") ? fobMemory : n.equals("getId") ? OdysseyExpanseSystem.HEGEMONY_FOB_ID
                : n.equals("getCustomEntityType") ? fobType() : null);
        StarSystemAPI alpha = system(OdysseyExpanseSystem.SYSTEM_ID, new Memory(), fob);
        systems.add(alpha);
        systems.add(system(OdysseyExpanseSystem.PAGASAE_ID, new Memory(), null));
        CampaignClockAPI clock = mock(CampaignClockAPI.class, (n, a) -> n.equals("getTimestamp") ? (Object) (long) (day * 1000f)
                : n.equals("getElapsedDaysSince") ? (Object) (day - (Long) a[0] / 1000f) : null);
        IntelManagerAPI manager = mock(IntelManagerAPI.class, (n, a) -> {
            if (n.equals("addIntel")) intel.add((IntelInfoPlugin) a[0]);
            return n.equals("getIntel") ? new ArrayList<>(intel) : null;
        });
        CampaignUIAPI ui = mock(CampaignUIAPI.class, (n, a) -> {
            if (n.equals("addMessage")) messages.add((String) a[0]);
            return null;
        });
        Global.setSector(mock(SectorAPI.class, (n, a) -> {
            switch (n) {
                case "getMemoryWithoutUpdate": return sector;
                case "getPlayerFleet": return player.api;
                case "getStarSystems": return new ArrayList<>(systems);
                case "getFaction": return HegemonyExpeditionFaction.ID.equals(a[0]) ? hef : faction((String) a[0]);
                case "getClock": return clock;
                case "getIntelManager": return manager;
                case "getCampaignUI": return ui;
                case "getImportantPeople": return mock(com.fs.starfarer.api.characters.ImportantPeopleAPI.class, (m, b) -> null);
            }
            return null;
        }));
        FleetMemberAPI[] built = new FleetMemberAPI[1];
        Global.setFactory(mock(com.fs.starfarer.api.FactoryAPI.class, (n, a) ->
                n.equals("createFleetMember") ? (built[0] = ship(String.valueOf(a[1]).contains("silent_raptor")
                        ? HefArmadaYard.SILENT_RAPTOR_HULL : CountryHome.HULL_ID)) : null));
        ShipVariantAPI variant = mock(ShipVariantAPI.class, (n, a) -> null);
        ShipVariantAPI stock = mock(ShipVariantAPI.class, (n, a) -> n.equals("clone") ? variant : null);
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n, a) -> n.equals("getColor") ? java.awt.Color.WHITE
                : n.equals("getVariant") && CountryHome.AI_VARIANT_ID.equals(a[0]) ? stock : null));
        sector.set(HefRequisitionCrews.HEGEMONY_ARRIVED, true);

        regeneration(alpha, fob);
        rogue();
        trust();
        deployment();
        rulesAndData();
        armadaWear();
        System.out.println("PASS VossCountryHomeRegression (" + checks + " checks)");
    }

    /** Run the game's DModManager against a five-D-mod save and a fresh hull. */
    static void armadaWear() {
        Fleet fleet = new Fleet("wear", hef, 1);
        Set<String> tags = Set.of(Tags.HULLMOD_DMOD, Tags.HULLMOD_DAMAGE);
        Map<String, HullModSpecAPI> specs = new LinkedHashMap<>();
        for (String id : List.of("one", "two", "three", "four", "five", "builtIn", "armor")) {
            Set<String> modTags = id.equals("armor") ? Set.of() : tags;
            specs.put(id, mock(HullModSpecAPI.class, (n, a) -> switch (n) {
                case "getId" -> id;
                case "getTags" -> modTags;
                case "hasTag" -> modTags.contains(a[0]);
                default -> null;
            }));
        }
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n, a) -> switch (n) {
            case "getHullModSpec" -> specs.get(a[0]);
            case "getAllHullModSpecs" -> new ArrayList<>(specs.values());
            default -> null;
        }));
        GenericPluginManagerAPI plugins = mock(GenericPluginManagerAPI.class, (n, a) -> null);
        Global.setSector(mock(SectorAPI.class, (n, a) -> switch (n) {
            case "getMemoryWithoutUpdate" -> sector;
            case "getGenericPlugins" -> plugins;
            default -> null;
        }));
        ShipHullSpecAPI parent = mock(ShipHullSpecAPI.class, (n, a) -> null);
        ShipHullSpecAPI hull = mock(ShipHullSpecAPI.class, (n, a) -> switch (n) {
            case "getDParentHull" -> parent;
            case "getBuiltInMods" -> List.of("builtIn");
            case "isDefaultDHull" -> true;
            case "getHints" -> EnumSet.noneOf(ShipHullSpecAPI.ShipTypeHints.class);
            default -> null;
        });
        List<Set<String>> mods = List.of(new LinkedHashSet<>(specs.keySet()),
                new LinkedHashSet<>(List.of("builtIn", "armor")));
        for (Set<String> installed : mods) {
            ShipVariantAPI[] variant = new ShipVariantAPI[1];
            variant[0] = mock(ShipVariantAPI.class, (n, a) -> switch (n) {
                case "getHullMods" -> installed;
                case "getHullSpec" -> hull;
                case "clone" -> variant[0];
                case "hasHullMod" -> installed.contains(a[0]);
                case "removePermaMod" -> installed.remove(a[0]);
                case "addPermaMod" -> installed.add((String) a[0]);
                default -> null;
            });
            fleet.ships.add(mock(FleetMemberAPI.class, (n, a) -> n.equals("getVariant") ? variant[0]
                    : n.equals("getHullSpec") ? hull : null));
        }
        sector.unset(HefArmadaYard.FINAL_ASSEMBLED);
        sector.unset(HefArmadaYard.FINAL_WEAKENED);
        HefArmadaYard.updateWear(fleet.api);
        check(mods.get(0).size() == 3 && mods.get(1).size() == 2, "Trim old wear and leave fresh ships clean");
        sector.set(HefArmadaYard.FINAL_WEAKENED, true);
        Fleet oldFinal = new Fleet("oldFinal", hef, 1);
        oldFinal.ships.addAll(fleet.ships.subList(1, 3));
        mods.get(0).addAll(specs.keySet());
        HefArmadaYard.updateWear(oldFinal.api);
        for (Set<String> installed : mods) {
            check(installed.containsAll(List.of("builtIn", "armor")) && installed.size() >= 3 && installed.size() <= 4,
                    "Final wear totals one or two and preserves built-ins and armor");
        }
        mods.get(0).addAll(specs.keySet());
        HefArmadaYard.updateWear(oldFinal.api);
        check(mods.get(0).size() == specs.size(), "Subsequent damage is left alone");
        Fleet avi = new Fleet(HefAviFleet.ID, hef, 0);
        class Fit {
            ShipHullSpecAPI spec = hull;
            final Set<String> fitted;
            Fit(Collection<String> ids) { fitted = new LinkedHashSet<>(ids); }
            ShipVariantAPI variant() {
                return mock(ShipVariantAPI.class, (n,a) -> switch(n) {
                    case "getHullMods" -> fitted;
                    case "getHullSpec" -> spec;
                    case "setHullSpecAPI" -> spec = (ShipHullSpecAPI) a[0];
                    case "removePermaMod", "removeMod" -> fitted.remove(a[0]);
                    case "clone" -> new Fit(fitted).variant();
                    default -> null;
                });
            }
        }
        var saved = new Fit(specs.keySet()).variant();
        ShipVariantAPI[] current = {saved};
        avi.ships.add(mock(FleetMemberAPI.class, (n,a) -> switch(n) {
            case "getVariant" -> current[0];
            case "setVariant" -> current[0] = (ShipVariantAPI) a[0];
            default -> null;
        }));
        HefAviFleet.removeWear(avi.api);
        check(current[0] == saved, "An ID alone is not Avi's fleet");
        avi.memory.set(HefAviFleet.MARKER, true);
        HefAviFleet.removeWear(avi.api);
        check(current[0].getHullMods().equals(Set.of("builtIn", "armor")) && current[0].getHullSpec() == parent
                && saved.getHullMods().size() == specs.size(), "Clean a copy and restore the undamaged hull");
        current[0] = new Fit(List.of("builtIn", "armor", "two")).variant();
        HefAviFleet.removeWear(avi.api);
        check(current[0].getHullMods().equals(Set.of("builtIn", "armor")), "Reinflation cannot leave new D-mods");
    }

    static String fobType() {
        try {
            Field f = OdysseyExpanseSystem.class.getDeclaredField("HEGEMONY_FOB_TYPE");
            f.setAccessible(true);
            return (String) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    static void regeneration(StarSystemAPI alpha, SectorEntityToken fob) throws Exception {
        MemoryAPI fobMemory = fob.getMemoryWithoutUpdate();
        new Fleet("x", hef, 21).api.setId(OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID);
        armada().where = alpha;
        check(!HefArmadaYard.unlocked() && !HefArmadaYard.canRebuild(), "Voss waits for the full bar");
        sector.set(HefWarIntel.PALATINE_READY, true);
        check(!HefArmadaYard.unlocked(), "An old ready flag alone cannot bypass Pagasae");
        sector.set(HegemonyExpeditionQuest.TFP_DEFEATED, true);
        sector.set(HefAviFleet.CODES, true);
        HefArmadaYard.sync();
        check(countryHome() == null, "Country Home never joins the ordinary armada, even before the war");
        // An older save can already have the ship when the player meets Voss.
        armada().ships.add(ship(CountryHome.HULL_ID));
        sector.set(HefArmadaYard.COUNTRY_HOME_JOINED, true);
        armada().battle = mock(BattleAPI.class, (n, a) -> null);
        HefArmadaYard.sync();
        check(countryHome() != null, "An ongoing battle keeps its roster");
        armada().battle = null;
        player.where = alpha;
        HefArmadaYard.sync();
        player.where = null;
        check(countryHome() == null && armada().ships.size() == 21 && !sector.contains(HefArmadaYard.LOSS_AT),
                "The idle armada releases an early Country Home without triggering a rebuild");
        sector.set(HegemonyExpeditionQuest.STARTED, true);
        check(sector.getInt(HefArmadaYard.FULL) == 21, "Full strength counts the warships");
        for (int i = 0; i < 5; i++) HefArmadaYard.sync();
        check(armada().ships.size() == 21 && !sector.contains(HefArmadaYard.LOSS_AT), "A whole armada is left alone");

        day = 10f;
        armada().ships.remove(5);
        HefArmadaYard.sync();
        long first = sector.getLong(HefArmadaYard.LOSS_AT);
        day = 20f;
        HefArmadaYard.sync();
        check(sector.getLong(HefArmadaYard.LOSS_AT) == first, "The rebuild clock runs from the loss");
        armada().ships.remove(5);
        HefArmadaYard.sync();
        check(sector.getLong(HefArmadaYard.LOSS_AT) == 20000L, "and starts over with a further loss");

        // Destroyed outright.
        entities.remove(OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID);
        day = 30f;
        HefArmadaYard.sync();
        check(sector.getLong(HefArmadaYard.LOSS_AT) == 30000L && HefArmadaYard.canRebuild(),
                "A destroyed armada is rebuilt as well");
        Field latch = OdysseyStrandedFleetsScript.class.getDeclaredField("VOSS_CREATION_LATCH");
        latch.setAccessible(true);
        sector.set((String) latch.get(null), true);
        Fleet fresh = new Fleet("y", hef, 26);
        fresh.where = alpha;
        day = 60f;
        int before = added;
        HefArmadaYard.replace(alpha, fob, fresh.api);
        check(armada() == fresh && added == before + 1, "A new armada stands at the forward base under the old ID");
        HefArmadaYard.sync();
        check(countryHome() == null && sector.getInt(HefArmadaYard.FULL) == 26
                && !sector.contains(HefArmadaYard.LOSS_AT), "at full strength, still without Country Home");

        // Depots: all three gone (none stand in this system).
        sector.set(depotsBuilt(), true);
        HegemonyExpeditionQuest.cutArmadaForDepots();
        int expected = 26;
        for (int i = 0; i < 3; i++) expected -= (int) Math.ceil((expected - 1) * 0.2f);
        check(HefArmadaYard.count(armada().api) == expected && sector.getInt(HefArmadaYard.FULL) == expected,
                "Every depot takes its fifth: 26 to " + expected + ", was " + HefArmadaYard.count(armada().api));
        HefArmadaYard.sync();
        check(!sector.contains(HefArmadaYard.LOSS_AT), "and the yard does not replace what the depots took");
        Fleet again = new Fleet("z", hef, 26);
        again.where = alpha;
        HefArmadaYard.replace(alpha, fob, again.api);
        HefArmadaYard.sync();
        HegemonyExpeditionQuest.cutArmadaForDepots();
        check(HefArmadaYard.count(again.api) == expected && sector.getInt(HefArmadaYard.FULL) == expected,
                "A rebuilt armada is just as much smaller");

        // Cambra Peregrini's fall no longer stops the rebuilding.
        cambraMemory.set(HefSiteDefense.DEFEATED, true);
        check(HefArmadaYard.canRebuild(), "Losses are still rebuilt after Cambra Peregrini falls");
        // (Its wear on the final fleet needs vanilla's D-mod tables; checked below by ship choice.)
        cambraMemory.unset(HefSiteDefense.DEFEATED);

        // The forward base (Palatine) is manned again 90 days after it falls, out of the player's sight.
        player.location.set(100000f, 0f);
        fobMemory.set(HegemonyBaseInteraction.DEFEATED, true);
        day = 70f;
        HefArmadaYard.sync();
        check(sector.getLong(HefArmadaYard.PALATINE_LOST_AT) == 70000L, "The forward base's loss is noted");
        day = 159f;
        HefArmadaYard.sync();
        check(fobMemory.getBoolean(HegemonyBaseInteraction.DEFEATED), "It stays beaten for 90 days");
        day = 160f;
        HefArmadaYard.sync();
        check(!fobMemory.getBoolean(HegemonyBaseInteraction.DEFEATED)
                && !sector.contains(HefArmadaYard.PALATINE_LOST_AT), "Then it is manned again");

        // Palatine's fall alone does not release the reserves.
        sector.set(HefWarIntel.FINAL_READY, true);
        armada().ships.add(ship(CountryHome.HULL_ID));
        HefArmadaYard.sync();
        check(countryHome() == null && !HefArmadaYard.canRebuild(), "Country Home waits for the report at Ithaca");
        sector.set(HefStations.PALATINE_REPORTED, true);
        com.fs.starfarer.api.characters.PersonAPI avi = mock(
                com.fs.starfarer.api.characters.PersonAPI.class, (n, a) -> null);
        Fleet aviEscorts = new Fleet("avi_escorts", hef, 9);
        FleetMemberAPI legion = armada().api.getFlagship();
        int beforeFinal = armada().ships.size();
        FleetMemberAPI eagle = ship(HefArmadaYard.SILENT_RAPTOR_HULL);
        HefArmadaYard.gatherFinal(armada().api, avi, eagle, aviEscorts.api);
        check(aviEscorts.ships.isEmpty() && armada().ships.size() == beforeFinal + 11
                && armada().api.getFlagship() == legion && HefAviFleet.TASK_FORCE_DP == 240f,
                "the 240 DP task force joins Voss with Country Home and a single Nightraptor");
        fobMemory.set(HegemonyBaseInteraction.DEFEATED, true);
        day = 200f;
        HefArmadaYard.sync();
        HefArmadaYard.sync();
        check(fobMemory.getBoolean(HegemonyBaseInteraction.DEFEATED), "A forward base lost now stays lost");
        FleetMemberAPI raptor = null;
        for (FleetMemberAPI member : armada().ships) if (HefArmadaYard.isSilentRaptor(member)) raptor = member;
        check(armada().ships.stream().filter(CountryHome::isCountryHome).count() == 1 && raptor != null,
                "The final fleet has exactly one Country Home alongside Nightraptor");
        check("Nightraptor".equals(raptor.getShipName()), "Avi's flagship is named Nightraptor");
        check(sector.getBoolean(HefArmadaYard.FINAL_ASSEMBLED), "and is gathered only once");
        check(!HefArmadaYard.wears(armada().api, countryHome()) && !HefArmadaYard.wears(armada().api, raptor)
                && !HefArmadaYard.wears(armada().api, armada().api.getFlagship())
                && HefArmadaYard.wears(armada().api, armada().ships.get(1)),
                "Cambra's fall wears every ship but Voss's flagship, Country Home and Nightraptor");
        int size = armada().ships.size();
        armada().ships.remove(3);
        HefArmadaYard.sync();
        check(armada().ships.size() == size - 1 && !sector.contains(HefArmadaYard.LOSS_AT),
                "Final-fleet losses are permanent");
        sector.set(depotsBuilt(), true);
        sector.set(HegemonyExpeditionQuest.ARMADA_DEPOT_CUTS, 0);
        HegemonyExpeditionQuest.cutArmadaForDepots();
        check(countryHome() != null, "Depots never take Country Home");
        boolean raptorLeft = false;
        for (FleetMemberAPI member : armada().ships) raptorLeft |= HefArmadaYard.isSilentRaptor(member);
        check(raptorLeft, "or Nightraptor");
        check(!sector.getBoolean(HefArmadaYard.FINAL_WEAKENED), "With Cambra standing the final fleet is not worn");
    }

    static String depotsBuilt() throws Exception {
        Field f = HegemonyExpeditionSites.class.getDeclaredField("DEPOTS_BUILT");
        f.setAccessible(true);
        return (String) f.get(null);
    }

    static void rogue() {
        day = 100f;
        CountryHome.sync();
        check(!sector.contains(CountryHome.PEACE_SINCE), "An unfriendly or merely neutral Voss keeps his ship");
        sector.set(HegemonyExpeditionQuest.STOOD_DOWN, true);
        CountryHome.sync();
        day = 129f;
        CountryHome.sync();
        check(!CountryHome.isRogue() && countryHome() != null, "Nothing happens for the first month of peace");
        sector.unset(HegemonyExpeditionQuest.STOOD_DOWN);
        CountryHome.sync();
        sector.set(HefVossTrust.ACCESS, true);
        CountryHome.sync();
        day = 150f;
        CountryHome.sync();
        check(!CountryHome.isRogue() && !sector.contains(CountryHome.PEACE_SINCE),
                "old base access cannot start the countdown");
        day = 160f;
        CountryHome.sync();
        check(!CountryHome.isRogue() && countryHome() != null, "trust alone never releases Country Home");
        sector.set(HegemonyExpeditionQuest.STOOD_DOWN, true);
        CountryHome.sync();
        day = 189f;
        CountryHome.sync();
        check(!CountryHome.isRogue(), "Daud's order starts its own month");
        day = 190f;
        CountryHome.sync();
        check(CountryHome.isRogue() && countryHome() == null && intel.size() == 1, "Then it leaves and the mission starts");
        check(CountryHome.status().contains("Menelaus") && CountryHome.canBrief(), "The mission points at Menelaus");
        HefArmadaYard.sync();
        check(countryHome() == null, "The yard does not bring it back");
        check(CountryHome.brief(null) && !CountryHome.canBrief() && !CountryHome.brief(null), "He briefs the player once");
        CountryHome.sync();
        check(intel.size() == 1 && CountryHome.status().contains("searching"), "Then he searches for it");

        Fleet wild = new Fleet(CountryHome.FLEET_ID, faction(Factions.THREAT), 12);
        wild.ships.add(ship(CountryHome.HULL_ID));
        sector.set(CountryHome.FOUND, true);
        CountryHome.DefeatListener listener = new CountryHome.DefeatListener();
        listener.reportBattleOccurred(wild.api, null, null);
        check(!sector.getBoolean(CountryHome.DESTROYED) && CountryHome.status().contains("Anatolia"),
                "Beating off part of the fleet is not enough");
        wild.ships.remove(12);
        listener.reportBattleOccurred(wild.api, null, null);
        check(sector.getBoolean(CountryHome.DESTROYED), "Destroying Country Home completes the mission");
        sector.unset(HefVossTrust.ACCESS);
        sector.unset(HegemonyExpeditionQuest.STOOD_DOWN);
    }

    static Battle battle(CampaignFleetAPI one, CampaignFleetAPI two) throws Exception {
        Field u = Unsafe.class.getDeclaredField("theUnsafe");
        u.setAccessible(true);
        Battle battle = (Battle) ((Unsafe) u.get(null)).allocateInstance(Battle.class);
        for (String side : List.of("sideOne", "snapshotSideOne", "sideTwo", "snapshotSideTwo")) {
            Field f = Battle.class.getDeclaredField(side);
            f.setAccessible(true);
            f.set(battle, new ArrayList<>(List.of(side.endsWith("One") ? one : two)));
        }
        return battle;
    }

    static void trust() throws Exception {
        entities.clear();
        LocationAPI here = mock(LocationAPI.class, (n, a) -> n.equals("getFleets") ? fleetsHere() : null);
        player.where = here;
        hefRelation = 0f;
        Fleet crew = new Fleet("crew", hef, 4);
        crew.memory.set(MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
        entities.put("crew", crew);
        String[] foes = {Factions.THREAT, IthacaThreatPolicy.FACTION_ID, Factions.DERELICT, Factions.PERSEAN};
        for (String id : foes) {
            Fleet foe = new Fleet("foe", faction(id), 4);
            foe.memory.set(MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
            if (id.equals(Factions.PERSEAN)) {
                check(!HefVossTrust.isFoe(foe.api), "An ordinary League fleet is not one of the three");
                Field marker = OdysseyStrandedFleetsScript.class.getDeclaredField("SILENT_WAKE_LEAGUE_MARKER");
                marker.setAccessible(true);
                foe.memory.set((String) marker.get(null), true);
            }
            for (String key : List.of(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE,
                    MemFlags.MEMORY_KEY_ALLOW_PLAYER_BATTLE_JOIN_TOFF, HefVossTrust.OURS)) crew.memory.unset(key);
            for (boolean first : new boolean[] {true, false}) {
                crew.battle = null;
                for (String key : List.of(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE,
                        MemFlags.MEMORY_KEY_ALLOW_PLAYER_BATTLE_JOIN_TOFF, HefVossTrust.OURS)) crew.memory.unset(key);
                Battle fight = first ? battle(crew.api, foe.api) : battle(foe.api, crew.api);
                crew.battle = fight;
                check(fight.pickSide(player.api) == BattleAPI.BattleSide.NO_JOIN, "A hostile crew would turn the player away");
                HefVossTrust.sync();
                check(fight.pickSide(player.api) == BattleAPI.BattleSide.NO_JOIN,
                        "The route no longer forces battle access against " + id);
            }
        }
        crew.battle = null;

        // Counting.
        Fleet foe = new Fleet("foe", faction(Factions.THREAT), 4);
        boolean[] atStart = {false};
        for (int i = 1; i <= HefVossTrust.HELPS_FOR_ACCESS; i++) {
            BattleAPI won = mock(BattleAPI.class, (n, a) -> {
                switch (n) {
                    case "isPlayerInvolved": return true;
                    case "isPlayerInvolvedAtStart": return atStart[0];
                    case "getPlayerSideSnapshot": return new ArrayList<>(List.of(player.api, crew.api));
                    case "getNonPlayerSideSnapshot": return new ArrayList<>(List.of(foe.api));
                }
                return null;
            });
            HefVossTrust.onBattle(foe.api, won);
            atStart[0] = true;
            HefVossTrust.onBattle(player.api, won);
            atStart[0] = false;
            check(sector.getInt(HefVossTrust.HELPS) == 0, "Losses and initiated fights earn nothing");
            HefVossTrust.onBattle(player.api, won);
            HefVossTrust.onBattle(player.api, won);
            check(sector.getInt(HefVossTrust.HELPS) == 0, "Helping the HEF earns nothing");
            HefVossTrust.sync();
            check(!HefVossTrust.hasAccess(), "The base stays closed");
        }
        check(!crew.memory.contains(HefVossTrust.OURS), "Battle assistance grants no truce");
        sector.set(HefVossTrust.ACCESS, true);
        sector.set(HefVossTrust.HELPS, 5);
        hefRelation = -0.1f;
        HefVossTrust.sync();
        check(!HefVossTrust.hasAccess() && !sector.getBoolean(HefVossTrust.ACCESS), "Old access is retired");
        hefRelation = 0.05f;
        HefVossTrust.sync();
        check(!HefVossTrust.hasAccess(), "An old count of five never reopens the base");
        sector.set(HegemonyExpeditionQuest.LOCKED, true);
        HefVossTrust.sync();
        check(!HefVossTrust.hasAccess(), "Turning on the HEF closes it for good");
        check(Arrays.asList(HegemonyExpeditionFaction.ENEMY_FACTIONS).contains(Factions.PERSEAN),
                "The HEF will fight the League survivors");
    }

    static void deployment() {
        Fleet fleet = new Fleet("f", hef, 3);
        FleetMemberAPI ship = ship(CountryHome.HULL_ID);
        List<EveryFrameCombatPlugin> plugins = new ArrayList<>();
        List<FleetMemberAPI> reserves = new ArrayList<>(List.of(ship("enforcer"), ship));
        List<Object> spawned = new ArrayList<>();
        CombatFleetManagerAPI manager = mock(CombatFleetManagerAPI.class, (n, a) -> {
            if (n.equals("spawnFleetMember")) spawned.add(a[0]);
            return n.equals("getReservesCopy") ? new ArrayList<>(reserves) : null;
        });
        CombatEngineAPI engine = mock(CombatEngineAPI.class, (n, a) -> {
            if (n.equals("addPlugin")) plugins.add((EveryFrameCombatPlugin) a[0]);
            if (n.equals("removePlugin")) plugins.remove(a[0]);
            return n.equals("getFleetManager") ? manager : null;
        });
        BattleAPI battle = mock(BattleAPI.class, (n, a) ->
                n.equals("getNonPlayerSide") ? new ArrayList<>(List.of(fleet.api)) : null);
        CountryHome.Deployment.addIfNeeded(engine, battle);
        check(plugins.isEmpty(), "A fight without it gets no plugin");
        fleet.ships.add(ship);
        CountryHome.Deployment.addIfNeeded(engine, battle);
        check(plugins.size() == 1, "A fight with it watches the reserves");
        for (int i = 0; i < 100 && !plugins.isEmpty(); i++) plugins.get(0).advance(0.1f, null);
        check(spawned.equals(List.of(ship)) && plugins.isEmpty(), "Left in reserve, it is put on the field once");
    }

    static void rulesAndData() throws Exception {
        Map<String, List<String>> rules = DialoguePortraitCoverageRegression.readRules(
                Files.readString(Path.of("data/campaign/rules.csv")));
        for (String page : List.of("chiefNavigatorHefShipyardDerelict", "chiefNavigatorHefShipyardManned",
                "chiefNavigatorHefShipyardBeaten")) {
            check(rules.get(page).get(5).contains("chief_navigator_hef_yard_inspect"), page + " can be inspected");
        }
        List<String> before = rules.get("chiefNavigatorHefYardInspect"), after = rules.get("chiefNavigatorHefYardInspectMoved");
        check(before.get(4).contains("TOP SECRET") && before.get(4).contains("past the Collapse")
                && !before.get(4).contains("battlecarrier") && after.get(4).contains("battlecarrier"),
                "The moved battlecarrier is seen only after the HEF arrive");
        check(after.get(2).contains(HefRequisitionCrews.HEGEMONY_ARRIVED.substring(1)), "by the arrival flag");
        String access = rules.get("chiefNavigatorHegemonyBaseAccess").get(2);
        for (String other : List.of("chiefNavigatorHegemonyBaseGrace", "chiefNavigatorHegemonyBaseDemand",
                "chiefNavigatorHegemonyBaseHostile")) {
            check(access.split("\\R").length > rules.get(other).get(2).split("\\R").length,
                    "The docking page outscores " + other);
        }
        check(access.contains("$global." + HefVossTrust.ACCESS.substring(1)), "It reads the access flag");
        check(rules.get("chiefNavigatorCountryHomeMenelaus").get(4).contains("Tetsu Kannon")
                && rules.get("chiefNavigatorCountryHomeMenelausOption").get(2).contains("canBriefCountryHome"),
                "Menelaus explains Country Home when it has gone rogue");
        check(Files.isRegularFile(Path.of("data/variants/" + CountryHome.VARIANT_ID + ".variant")), "The variant exists");
    }
}
