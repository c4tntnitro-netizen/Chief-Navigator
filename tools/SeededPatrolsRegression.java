package chiefnavigator.quest;

import com.fs.starfarer.api.FactoryAPI;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI;
import com.fs.starfarer.api.campaign.ai.ModularFleetAIAPI;
import com.fs.starfarer.api.campaign.ai.NavigationModulePlugin;
import com.fs.starfarer.api.campaign.ai.TacticalModulePlugin;
import com.fs.starfarer.api.campaign.listeners.FleetEventListener;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import com.fs.starfarer.api.characters.OfficerDataAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberStatusAPI;
import com.fs.starfarer.api.fleet.MutableFleetStatsAPI;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;
import com.fs.starfarer.api.impl.campaign.BattleAutoresolverPluginImpl;
import com.fs.starfarer.api.impl.campaign.fleets.SeededFleetManager;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.*;
import org.lwjgl.util.vector.Vector2f;

/**
 * The seeded Orion Knot patrols: vanilla SeededFleetManager inflation within 1 LY,
 * identical respawn of undamaged fleets, kept damaged fleets, dropped seeds for killed
 * fleets, timed top-up, abort-despawn cleared so far-away despawn works, spawn points
 * clear of the player, legacy fleet retirement, Budai's first-entry gate, and the
 * bastion-safe autoresolver.
 */
public final class SeededPatrolsRegression {
    private interface Call { Object invoke(String name, Object[] args); }

    private static <T> T mock(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (proxy, method, args) -> {
                    if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                    if (method.getName().equals("equals")) return proxy == args[0];
                    Object value = call.invoke(method.getName(), args);
                    if (value != null) return value;
                    Class<?> result = method.getReturnType();
                    if (result == Set.class) return new HashSet<>();
                    if (result == List.class || result == Collection.class) return new ArrayList<>();
                    if (result == boolean.class) return false;
                    if (result == int.class) return 0;
                    if (result == long.class) return 0L;
                    if (result == float.class) return 0f;
                    if (result == double.class) return 0d;
                    return null;
                }));
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static final class Memory {
        final Map<String, Object> values = new HashMap<>();
        final MemoryAPI api = mock(MemoryAPI.class, (name, args) -> {
            Object value = args == null || args.length == 0 ? null : values.get(args[0]);
            switch (name) {
                case "get": return value;
                case "getBoolean": return Boolean.TRUE.equals(value);
                case "getString": return value instanceof String ? value : null;
                case "getInt": return value instanceof Number ? ((Number) value).intValue() : 0;
                case "getLong": return value instanceof Number ? ((Number) value).longValue() : 0L;
                case "getFloat": return value instanceof Number ? ((Number) value).floatValue() : 0f;
                case "contains": return values.containsKey(args[0]);
                case "set": values.put((String) args[0], args[1]); break;
                case "unset": values.remove(args[0]); break;
                default: break;
            }
            return null;
        });
    }

    private static final class Member {
        final String variant;
        final String hull;
        int resets;
        final FleetMemberAPI api;
        Member(String variant, String hull) {
            this.variant = variant;
            this.hull = hull;
            ShipHullSpecAPI spec = mock(ShipHullSpecAPI.class, (name, args) -> {
                if (name.equals("getHullId") || name.equals("getBaseHullId")) return this.hull;
                return null;
            });
            ShipVariantAPI fit = mock(ShipVariantAPI.class, (name, args) -> {
                if (name.equals("getHullSpec")) return spec;
                if (name.equals("getHullVariantId")) return this.variant;
                return null;
            });
            RepairTrackerAPI repair = mock(RepairTrackerAPI.class,
                    (name, args) -> name.equals("getMaxCR") ? 0.7f : null);
            FleetMemberStatusAPI status = mock(FleetMemberStatusAPI.class, (name, args) -> {
                if (name.equals("resetDamageTaken")) resets++;
                return null;
            });
            api = mock(FleetMemberAPI.class, (name, args) -> {
                if (name.equals("getHullId")) return this.hull;
                if (name.equals("getHullSpec")) return spec;
                if (name.equals("getVariant")) return fit;
                if (name.equals("getRepairTracker")) return repair;
                if (name.equals("getStatus")) return status;
                return null;
            });
        }
        Member(String variant) {
            this(variant, variant.contains("_") ? variant.substring(0, variant.lastIndexOf('_')) : variant);
        }
    }

    private static final Vector2f SYSTEM_HYPER = new Vector2f(0f, 0f);

    private final class Fleet {
        final Memory memory = new Memory();
        final List<FleetMemberAPI> members = new ArrayList<>();
        final List<FleetEventListener> listeners = new ArrayList<>();
        final Vector2f position = new Vector2f();
        CampaignFleetAPI api;
        String id, name, faction;
        LocationAPI location;
        boolean player, despawning, inBattle;
        Boolean abortDespawn;
        FleetAssignment order;
        SectorEntityToken orderTarget;

        Fleet(String faction) {
            this.faction = faction;
            NavigationModulePlugin navigation = mock(NavigationModulePlugin.class, (m, a) -> null);
            TacticalModulePlugin tactical = mock(TacticalModulePlugin.class, (m, a) -> null);
            ModularFleetAIAPI ai = mock(ModularFleetAIAPI.class, (m, a) -> {
                if (m.equals("getNavModule")) return navigation;
                if (m.equals("getTacticalModule")) return tactical;
                return null;
            });
            FactionAPI identity = mock(FactionAPI.class, (m, a) -> m.equals("getId") ? this.faction : null);
            MutableFleetStatsAPI stats = mock(MutableFleetStatsAPI.class, (m, a) ->
                    m.equals("getSensorStrengthMod") || m.equals("getSensorRangeMod") ? new StatBonus() : null);
            FleetDataAPI roster = mock(FleetDataAPI.class, (m, a) -> {
                if (m.equals("getMembersListCopy")) return new ArrayList<>(members);
                if (m.equals("addFleetMember")) members.add((FleetMemberAPI) a[0]);
                if (m.equals("getOfficerData") && player && sinniAboard) {
                    return mock(OfficerDataAPI.class, (x, y) -> null);
                }
                return null;
            });
            BattleAPI battle = mock(BattleAPI.class, (m, a) -> null);
            api = mock(CampaignFleetAPI.class, (m, a) -> {
                switch (m) {
                    case "getId": return id;
                    case "setId": id = (String) a[0]; break;
                    case "getName": return name;
                    case "setName": name = (String) a[0]; break;
                    case "getFaction": return identity;
                    case "setFaction": this.faction = (String) a[0]; break;
                    case "getMemoryWithoutUpdate": return memory.api;
                    case "getFleetData": return roster;
                    case "getStats": return stats;
                    case "getAI": return ai;
                    case "getDetectedRangeMod": return new StatBonus();
                    case "getEventListeners": return listeners;
                    case "addEventListener": listeners.add((FleetEventListener) a[0]); break;
                    case "isPlayerFleet": return player;
                    case "getContainingLocation": return location;
                    case "isEmpty": return members.isEmpty();
                    case "isAlive": return !members.isEmpty() && !despawning;
                    case "isDespawning": return despawning;
                    case "getFleetPoints": return members.size() * 5;
                    case "setAbortDespawn": abortDespawn = (Boolean) a[0]; break;
                    case "getAbortDespawn": return abortDespawn;
                    case "despawn":
                        CampaignEventListener.FleetDespawnReason reason = a == null || a.length == 0
                                ? CampaignEventListener.FleetDespawnReason.OTHER
                                : (CampaignEventListener.FleetDespawnReason) a[0];
                        for (FleetEventListener listener : new ArrayList<>(listeners)) {
                            listener.reportFleetDespawnedToListener(api, reason, null);
                        }
                        // Native despawn fires listeners, then honours abort-despawn once.
                        if (Boolean.TRUE.equals(abortDespawn)) {
                            abortDespawn = null;
                        } else {
                            despawning = true;
                            removeFromLocation(this);
                        }
                        break;
                    case "getBattle": return inBattle ? battle : null;
                    case "getLocation": return position;
                    case "getLocationInHyperspace":
                        return player ? playerHyper : SYSTEM_HYPER;
                    case "setLocation": position.set((Float) a[0], (Float) a[1]); break;
                    case "getCurrentAssignment":
                        if (order == null) return null;
                        FleetAssignment o = order;
                        SectorEntityToken t = orderTarget;
                        return mock(FleetAssignmentDataAPI.class, (x, y) -> {
                            if (x.equals("getAssignment")) return o;
                            if (x.equals("getTarget")) return t;
                            return null;
                        });
                    case "clearAssignments": order = null; orderTarget = null; break;
                    case "addAssignment":
                        if (order == null) {
                            order = (FleetAssignment) a[0];
                            orderTarget = (SectorEntityToken) a[1];
                        }
                        break;
                    default: break;
                }
                return null;
            });
        }
    }

    // ---- fixture ----
    final Memory saved = new Memory();
    final Map<CampaignFleetAPI, Fleet> fleetStates = new IdentityHashMap<>();
    final Map<String, SectorEntityToken> local = new LinkedHashMap<>();
    final List<Member> createdMembers = new ArrayList<>();
    final List<PlanetAPI> planets = new ArrayList<>();
    final Vector2f center = new Vector2f(0f, 0f);
    final Vector2f habitatPosition = new Vector2f(9000f, 0f);
    final Vector2f jumpPosition = new Vector2f(-9000f, 4000f);
    final Vector2f playerHyper = new Vector2f(100000f, 0f);
    final StarSystemAPI system;
    final SectorEntityToken centerToken;
    final Fleet playerFleet;
    double days;
    int factoryCalls;
    boolean entered, sinniAboard;
    String systemId = OdysseyExpanseSystem.MESSINA_ID;

    SeededPatrolsRegression() {
        centerToken = token("center", center);
        local.put(AviciHabitatEncounter.HABITAT_ID, token(AviciHabitatEncounter.HABITAT_ID, habitatPosition));
        SectorEntityToken jump = token("arrival", jumpPosition);
        Memory systemMemory = new Memory();
        systemMemory.values.put("$chief_navigator_odyssey_authored_system_v1", true);
        system = mock(StarSystemAPI.class, (m, a) -> {
            switch (m) {
                case "getId": case "getOptionalUniqueId": return systemId;
                case "isEnteredByPlayer": return entered;
                case "getMemoryWithoutUpdate": return systemMemory.api;
                case "getCenter": return centerToken;
                case "getLocation": return SYSTEM_HYPER;
                case "getEntityById": return local.get(a[0]);
                case "getJumpPoints": return Collections.singletonList(jump);
                case "getPlanets": return new ArrayList<>(planets);
                case "getFleets": {
                    List<CampaignFleetAPI> result = new ArrayList<>();
                    for (SectorEntityToken e : local.values()) {
                        if (e instanceof CampaignFleetAPI) result.add((CampaignFleetAPI) e);
                    }
                    return result;
                }
                case "addEntity": {
                    CampaignFleetAPI fleet = (CampaignFleetAPI) a[0];
                    local.put(fleet.getId(), fleet);
                    fleetStates.get(fleet).location = (LocationAPI) proxySelf();
                    break;
                }
                case "removeEntity": {
                    Fleet f = fleetStates.get(a[0]);
                    if (f != null) removeFromLocation(f);
                    break;
                }
                default: break;
            }
            return null;
        });
        playerFleet = new Fleet(Factions.PLAYER);
        playerFleet.player = true;
        fleetStates.put(playerFleet.api, playerFleet);
        CampaignClockAPI clock = mock(CampaignClockAPI.class, (m, a) -> {
            if (m.equals("getTimestamp")) return Math.round(days * 1000d);
            if (m.equals("getElapsedDaysSince")) return (float) (days - ((Long) a[0]) / 1000d);
            if (m.equals("convertToDays")) return ((Number) a[0]).floatValue();
            return null;
        });
        CampaignUIAPI ui = mock(CampaignUIAPI.class, (m, a) -> null);
        PersonAPI sinni = mock(PersonAPI.class, (m, a) -> null);
        ImportantPeopleAPI people = mock(ImportantPeopleAPI.class,
                (m, a) -> m.equals("getPerson") && SinniContact.PERSON_ID.equals(a[0]) ? sinni : null);
        Global.setSettings(mock(SettingsAPI.class, (m, a) -> {
            if (m.equals("getColor")) return Color.WHITE;
            if (m.equals("getFloat") && "unitsPerLightYear".equals(a[0])) return 2000f;
            if (m.equals("getVariant")) return new Member((String) a[0]).api.getVariant();
            return null;
        }));
        Global.setSector(mock(SectorAPI.class, (m, a) -> {
            switch (m) {
                case "getMemoryWithoutUpdate": return saved.api;
                case "getClock": return clock;
                case "getCampaignUI": return ui;
                case "getPlayerFleet": return playerFleet.api;
                case "getImportantPeople": return people;
                case "getStarSystems": return Collections.singletonList(system);
                case "getAllLocations": return Collections.singletonList(system);
                default: return null;
            }
        }));
        Global.setFactory(mock(FactoryAPI.class, (m, a) -> {
            if (m.equals("createEmptyFleet")) {
                factoryCalls++;
                Fleet fleet = new Fleet((String) a[0]);
                fleetStates.put(fleet.api, fleet);
                return fleet.api;
            }
            if (m.equals("createFleetMember")) {
                Member member = new Member((String) a[1]);
                createdMembers.add(member);
                return member.api;
            }
            throw new AssertionError("Unexpected factory call: " + m);
        }));
    }

    private Object proxySelf() { return system; }

    private void removeFromLocation(Fleet fleet) {
        local.remove(fleet.id, fleet.api);
        fleet.location = null;
    }

    private static SectorEntityToken token(String id, Vector2f position) {
        return mock(SectorEntityToken.class, (m, a) -> {
            if (m.equals("getId")) return id;
            if (m.equals("getLocation")) return position;
            return null;
        });
    }

    private PlanetAPI planet(float x, float y) {
        Vector2f at = new Vector2f(x, y);
        return mock(PlanetAPI.class, (m, a) -> {
            if (m.equals("getLocation")) return at;
            if (m.equals("getRadius")) return 200f;
            return null;
        });
    }

    private void playerAtLY(float ly) { playerHyper.set(ly * 2000f, 0f); }

    private List<Fleet> liveFleets() {
        List<Fleet> result = new ArrayList<>();
        for (SectorEntityToken e : local.values()) {
            if (e instanceof CampaignFleetAPI && OrionSeededPatrols.isSeededPatrol((CampaignFleetAPI) e)) {
                result.add(fleetStates.get(e));
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static List<SeededFleetManager.SeededFleet> seeds(SeededFleetManager manager) throws Exception {
        Field field = SeededFleetManager.class.getDeclaredField("fleets");
        field.setAccessible(true);
        return (List<SeededFleetManager.SeededFleet>) field.get(manager);
    }

    private static List<String> roster(Fleet fleet) {
        List<String> result = new ArrayList<>();
        for (FleetMemberAPI member : fleet.members) result.add(member.getVariant().getHullVariantId());
        return result;
    }

    // ---- checks ----

    private static void dwellerSeedsInflateAndDespawn() throws Exception {
        SeededPatrolsRegression f = new SeededPatrolsRegression();
        OrionSeededPatrols manager = new OrionSeededPatrols(f.system, "avici_dwellers",
                OrionSeededPatrols.Kind.DWELLERS, 4, "manifesting within Avici", 25f, 35f);
        check(seeds(manager).size() == 4, "A new manager starts with its maximum seeds");

        f.playerAtLY(5f);
        manager.advance(0.01f);
        check(f.factoryCalls == 0 && f.liveFleets().isEmpty(),
                "No fleet exists while the player is more than 1 LY away");

        f.playerAtLY(0.5f);
        manager.advance(0.01f);
        List<Fleet> first = f.liveFleets();
        check(first.size() == 4, "All seeds inflate within 1 LY, got " + first.size());
        Map<String, List<String>> rosters = new HashMap<>();
        for (Fleet fleet : first) {
            float fromCenter = Misc.getDistance(fleet.position, f.center);
            check(AviciDwellerPopulation.isOwnedFleet(fleet.api)
                            && Factions.DWELLER.equals(fleet.faction)
                            && fleet.id.startsWith(AviciDwellerPopulation.SEEDED_PREFIX),
                    "Seeded Dwellers keep Avici patrol ownership for the nonhuman interaction");
            check(!Boolean.TRUE.equals(fleet.abortDespawn),
                    "Seeded fleets must allow vanilla's far-away despawn");
            check(fleet.order == FleetAssignment.PATROL_SYSTEM && fleet.orderTarget == f.centerToken,
                    "Dwellers patrol Avici");
            check(fromCenter >= 18000f && fromCenter <= 27000f
                            && Misc.getDistance(fleet.position, f.habitatPosition) >= 8000f
                            && Misc.getDistance(fleet.position, f.jumpPosition) >= 6000f,
                    "Dwellers appear far out, clear of Kshaya and the jump point: " + fleet.position);
            check(fleet.memory.values.containsKey(MemFlags.MEMORY_KEY_NO_JUMP)
                            && Boolean.TRUE.equals(fleet.memory.values.get(MemFlags.MAY_GO_INTO_ABYSS)),
                    "Dwellers keep the old patrol flags");
            rosters.put(fleet.id, roster(fleet));
        }

        f.playerAtLY(2.5f);
        manager.advance(0.01f);
        check(f.liveFleets().isEmpty() && seeds(manager).size() == 4,
                "Undamaged fleets despawn beyond 2 LY and keep their seeds");

        f.playerAtLY(0.5f);
        manager.advance(0.01f);
        List<Fleet> second = f.liveFleets();
        check(second.size() == 4, "Seeds inflate again on return");
        for (Fleet fleet : second) {
            check(rosters.containsKey(fleet.id) && rosters.get(fleet.id).equals(roster(fleet)),
                    "A respawned seed is the same fleet: " + fleet.id);
        }

        // A damaged fleet stays when the player leaves.
        Fleet damaged = second.get(0);
        damaged.members.remove(0);
        f.playerAtLY(2.5f);
        manager.advance(0.01f);
        check(f.liveFleets().size() == 1 && f.liveFleets().get(0) == damaged,
                "A damaged fleet is not despawned for distance");

        // A destroyed fleet loses its seed; the top-up restores it.
        damaged.api.despawn(CampaignEventListener.FleetDespawnReason.DESTROYED_BY_BATTLE, null);
        check(seeds(manager).size() == 3, "A killed fleet's seed is dropped");
        manager.advance(36f);
        check(seeds(manager).size() == 4, "The timed top-up refills the seed list");
        f.playerAtLY(0.5f);
        manager.advance(0.01f);
        check(f.liveFleets().size() == 4, "The new seed inflates like the others");
    }

    private static void dronesClearAbortDespawnAndAvoidPlayer() throws Exception {
        SeededPatrolsRegression f = new SeededPatrolsRegression();
        f.systemId = OdysseyExpanseSystem.SYSTEM_ID;
        f.planets.add(f.planet(1000f, 0f));
        f.planets.add(f.planet(12000f, 0f));
        f.playerFleet.location = f.system;
        f.playerFleet.position.set(1200f, 0f);
        OrionSeededPatrols manager = new OrionSeededPatrols(f.system, "alpha_drones",
                OrionSeededPatrols.Kind.DRONES, 2, "roaming", 6f, 14f);
        f.playerAtLY(0f);
        manager.advance(0.01f);
        List<Fleet> drones = f.liveFleets();
        check(drones.size() == 2, "Drone seeds inflate");
        for (Fleet fleet : drones) {
            check(Factions.DERELICT.equals(fleet.faction), "Drone packs are vanilla Derelict");
            check(Boolean.FALSE.equals(fleet.abortDespawn),
                    "configureHostileFleet's abort-despawn must be cleared for seeded fleets");
            check(Misc.getDistance(fleet.position, f.playerFleet.position)
                            >= OrionSeededPatrols.MIN_SPAWN_DISTANCE_FROM_PLAYER,
                    "Spawn points stay 5000 from the player: " + fleet.position);
        }
        f.playerFleet.location = null;
        f.playerAtLY(3f);
        manager.advance(0.01f);
        check(f.liveFleets().isEmpty(),
                "Drone packs despawn when the player leaves (they would stay with abort-despawn set)");
    }

    private static void feedingMassesSeeded() throws Exception {
        SeededPatrolsRegression f = new SeededPatrolsRegression();
        f.systemId = OdysseyExpanseSystem.DEVOURED_REACH_ID;
        OrionSeededPatrols manager = new OrionSeededPatrols(f.system, OrionSeededPatrols.FEEDING_KEY,
                OrionSeededPatrols.Kind.FEEDING, 3, "feeding on the Devoured Ring", 3f, 5f);
        f.playerAtLY(0.5f);
        manager.advance(0.01f);
        List<Fleet> masses = f.liveFleets();
        check(masses.size() == 3, "Feeding mass seeds inflate near Anatolia, got " + masses.size());
        Method isMass = OdysseyPredatorScript.class.getDeclaredMethod(
                "isDevouredFeedingMass", CampaignFleetAPI.class);
        isMass.setAccessible(true);
        for (Fleet fleet : masses) {
            float fromTarget = Misc.getDistance(fleet.position, f.center);
            check(Factions.THREAT.equals(fleet.faction) && !fleet.members.isEmpty()
                            && Boolean.TRUE.equals(fleet.memory.values.get(OdysseyPredatorScript.STARVING_THREAT_MARKER)),
                    "Feeding masses are Starving Threat fleets");
            check((Boolean) isMass.invoke(null, fleet.api),
                    "Seeded feeding masses keep the Threshold clearance and jump avoidance");
            check(fleet.order == FleetAssignment.ORBIT_AGGRESSIVE && fleet.orderTarget == f.centerToken,
                    "Feeding masses orbit their target (the system center when the Ring is absent)");
            check(fromTarget >= 400f && fromTarget <= 1200f,
                    "Feeding masses start beside their target: " + fromTarget);
            check(Boolean.FALSE.equals(fleet.abortDespawn),
                    "Feeding masses allow vanilla's far-away despawn");
        }
        f.playerAtLY(3f);
        manager.advance(0.01f);
        check(f.liveFleets().isEmpty() && seeds(manager).size() == 3,
                "Feeding masses despawn when the player leaves and keep their seeds");
    }

    private static void peregriniPatrols() throws Exception {
        // Patrols draw from the three Peregrini flagships and keep an Enforcer escort.
        Set<String> leads = new HashSet<>();
        for (int seed = 0; seed < 40; seed++) {
            com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3 params =
                    PeregriniPatrols.params(new Vector2f(), new Random(seed));
            leads.add(params.flagshipVariantId);
            check(params.flagshipVariantId.equals(PeregriniPatrols.params(new Vector2f(), new Random(seed)).flagshipVariantId),
                    "A patrol keeps its flagship when its seed is reloaded");
            check(PeregriniFleets.TEMPLATE_FACTION.equals(params.factionId) && params.maxShipSize == 3
                            && params.combatPts >= 40f && params.combatPts <= 60f
                            && params.addShips.contains(PeregriniPatrols.ESCORT),
                    "Support ships are cruiser-sized or smaller");
        }
        check(leads.equals(Set.of(PeregriniFleets.EAGLE, PeregriniFleets.FALCON, PeregriniFleets.LEGION)),
                "Eagles, Falcons and Legions all lead patrols: " + leads);
        leads.add(PeregriniPatrols.ESCORT);
        for (String variant : leads) {
            check(new java.io.File("data/variants/" + variant + ".variant").isFile(), variant + " exists");
        }

        // Around Cambra Peregrini.
        SeededPatrolsRegression f = new SeededPatrolsRegression();
        f.systemId = OdysseyExpanseSystem.PAGASAE_ID;
        Vector2f yardAt = new Vector2f(6000f, 2000f);
        SectorEntityToken yard = token(HefSiteDefense.CAMBRA_ID, yardAt);
        f.local.put(HefSiteDefense.CAMBRA_ID, yard);
        Fleet patrol = f.new Fleet(Factions.HEGEMONY);
        patrol.position.set(-20000f, 0f);
        PeregriniPatrols.configure(patrol.api, f.system, new Random(5));
        Map<String, Object> flags = patrol.memory.values;
        float leash = (Float) flags.get(MemFlags.FLEET_PATROL_DISTANCE);
        check(patrol.order == FleetAssignment.DEFEND_LOCATION && patrol.orderTarget == yard
                        && leash >= 1200f && leash <= 2600f
                        && Math.abs(Misc.getDistance(patrol.position, yardAt) - leash) < 5f,
                "The Pagasae patrol starts on its leash around Cambra: " + patrol.position);
        check(PeregriniFleets.TEMPLATE_FACTION.equals(patrol.faction)
                        && PeregriniFleets.FLEET_NAME.equals(patrol.name)
                        && !flags.containsKey(MemFlags.MEMORY_KEY_MAKE_HOSTILE)
                        && Boolean.TRUE.equals(flags.get(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE))
                        && Boolean.TRUE.equals(flags.get(MemFlags.MEMORY_KEY_SAW_PLAYER_WITH_TRANSPONDER_ON))
                        && Boolean.TRUE.equals(flags.get(MemFlags.MEMORY_KEY_NO_JUMP))
                        && !flags.containsKey(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE),
                "A patrol is only as hostile as its faction, and stays in its system");
        f.playerFleet.location = f.system;
        f.playerFleet.position.set(yardAt.x, yardAt.y);
        Fleet late = f.new Fleet(Factions.HEGEMONY);
        late.position.set(-20000f, 0f);
        PeregriniPatrols.configure(late.api, f.system, new Random(5));
        check(late.position.x == -20000f && late.order == FleetAssignment.DEFEND_LOCATION,
                "With the player at Cambra a patrol flies in from its far spawn point");

        // In Alpha Odyssey OrionSeededPatrols gives the system patrol.
        f.local.remove(HefSiteDefense.CAMBRA_ID);
        Fleet scout = f.new Fleet(Factions.HEGEMONY);
        PeregriniPatrols.configure(scout.api, f.system, new Random(5));
        check(scout.order == null && !scout.memory.values.containsKey(MemFlags.FLEET_PATROL_DISTANCE),
                "The Alpha Odyssey patrol has no post of its own");

        // Nothing new once Task Force Peregrinus is beaten.
        f.playerFleet.location = null;
        f.playerAtLY(5f);
        OrionSeededPatrols manager = new OrionSeededPatrols(f.system, PeregriniPatrols.PAGASAE_KEY,
                OrionSeededPatrols.Kind.PEREGRINI, 2, PeregriniPatrols.CAMBRA_TEXT, 10f, 20f);
        manager.advance(1f);
        check(seeds(manager).size() == 2 && !PeregriniPatrols.isOver(), "Two patrols wait around Cambra");
        f.saved.api.set(HegemonyExpeditionQuest.TFP_DEFEATED, true);
        check(PeregriniPatrols.isOver(), "Cambra's fall ends the patrols");
        for (int day = 0; day < 60; day++) manager.advance(1f);
        check(seeds(manager).isEmpty(), "No patrols appear after Cambra Peregrini falls");
        var alpha = new OrionSeededPatrols(f.system, OdysseyStrandedFleetsScript.HEGEMONY_PATROL_KEY,
                OrionSeededPatrols.Kind.HEGEMONY, 3, "roaming", 10f, 20f);
        var pagasae = new OrionSeededPatrols(f.system, HegemonyExpeditionSites.PAGASAE_PATROL_KEY,
                OrionSeededPatrols.Kind.HEGEMONY, 2, "roaming", 10f, 20f);
        var cordon = new OrionSeededPatrols(f.system, OdysseyStrandedFleetsScript.FOXTROT_PATROL_KEY,
                OrionSeededPatrols.Kind.FOXTROT, 3, "guarding", 10f, 20f);
        alpha.advance(1f);
        pagasae.advance(1f);
        check(seeds(alpha).size() == 3 && seeds(pagasae).size() == 1, "Cambra cuts Pagasae patrols");
        f.saved.api.set(HefStations.PALATINE_LOST, true);
        alpha.advance(30f);
        cordon.advance(30f);
        check(seeds(alpha).size() == 1 && seeds(cordon).isEmpty(), "Palatine ends the cordon");
        f.saved.api.set(HegemonyExpeditionQuest.DEFEATED, true);
        seeds(alpha).clear();
        for (int day = 0; day < 60; day++) {
            alpha.advance(1f);
            pagasae.advance(1f);
        }
        check(seeds(alpha).isEmpty() && seeds(pagasae).isEmpty(), "ordinary patrols stop after defeat in both systems");
        f.saved.api.unset(HegemonyExpeditionQuest.DEFEATED);
        f.saved.api.unset(HefStations.PALATINE_LOST);
        OrionSeededPatrols drones = new OrionSeededPatrols(f.system, "alpha_drones",
                OrionSeededPatrols.Kind.DRONES, 2, "roaming", 6f, 14f);
        drones.advance(1f);
        check(seeds(drones).size() == 2, "Other patrols are unaffected");
        String rules = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
                "src/chiefnavigator/quest/HegemonyExpeditionSites.java")), java.nio.charset.StandardCharsets.UTF_8);
        check(rules.contains("PeregriniPatrols.installInAlpha(alpha);")
                        && rules.contains("PeregriniPatrols.installInPagasae(pagasae);"),
                "The HEF site upkeep installs both patrol managers");
    }

    private static void legacyAviciPatrolsRetire() {
        SeededPatrolsRegression f = new SeededPatrolsRegression();
        Fleet idle = f.new Fleet(Factions.DWELLER);
        Fleet busy = f.new Fleet(Factions.DWELLER);
        Fleet[] legacy = {idle, busy};
        for (int i = 0; i < legacy.length; i++) {
            Fleet fleet = legacy[i];
            fleet.id = AviciDwellerPopulation.id(i);
            fleet.members.add(new Member("shrouded_tendril_Roiling").api);
            fleet.memory.values.put(AviciDwellerPopulation.PATROL_MARKER, true);
            fleet.abortDespawn = true;
            f.fleetStates.put(fleet.api, fleet);
            f.local.put(fleet.id, fleet.api);
            fleet.location = f.system;
        }
        busy.inBattle = true;
        check(!AviciDwellerPopulation.retireLegacyPatrols(), "A fleet in battle defers the latch");
        check(!f.local.containsKey(idle.id) && idle.despawning, "An idle legacy patrol fades out");
        check(f.local.containsKey(busy.id), "A legacy patrol in battle is left alone");
        busy.inBattle = false;
        check(AviciDwellerPopulation.retireLegacyPatrols() && !f.local.containsKey(busy.id),
                "The retirement completes once the battle ends");
    }

    private static Object spawnBudai(SeededPatrolsRegression f) throws Exception {
        Method spawn = OdysseyPredatorScript.class.getDeclaredMethod("spawnCharybdis", StarSystemAPI.class);
        spawn.setAccessible(true);
        return spawn.invoke(null, f.system);
    }

    private static void budaiFirstEntryGate() throws Exception {
        String complete = "$chief_navigator_sinni_vignette_complete_avici";
        SeededPatrolsRegression f = new SeededPatrolsRegression();
        check(spawnBudai(f) == null, "Budai waits for the first visit to Avici");

        f = new SeededPatrolsRegression();
        f.entered = true;
        check(spawnBudai(f) != null, "Without Sinni aboard Budai spawns on the first visit");

        f = new SeededPatrolsRegression();
        f.entered = true;
        f.sinniAboard = true;
        f.saved.values.put(SinniBarEvent.STARTED, true);
        check(spawnBudai(f) == null, "With Sinni aboard Budai waits for her Avici arrival scene");
        f.saved.values.put(complete, true);
        check(spawnBudai(f) != null, "Budai spawns once the Avici scene is complete");

        f = new SeededPatrolsRegression();
        f.saved.values.put(complete, true);
        check(spawnBudai(f) != null, "Older saves that finished the Avici scene still spawn Budai");
    }

    private static void bastionAutoresolver() throws Exception {
        SeededPatrolsRegression f = new SeededPatrolsRegression();
        Fleet bastion = f.new Fleet("chief_navigator_domain_combat_guard");
        Member wall = new Member("chief_navigator_ithaca_intact_base_Standard",
                "chief_navigator_ithaca_intact_base");
        bastion.members.add(wall.api);
        Fleet threat = f.new Fleet(Factions.THREAT);
        threat.members.add(new Member("chief_navigator_starving_skirmish_Type100").api);
        BattleAPI withBastion = mock(BattleAPI.class, (m, a) -> {
            if (m.equals("getBothSides")) return Arrays.asList(threat.api, bastion.api);
            if (m.equals("getCombinedOne")) return bastion.api;
            if (m.equals("getCombinedTwo")) return threat.api;
            return null;
        });
        BattleAPI without = mock(BattleAPI.class, (m, a) -> {
            if (m.equals("getBothSides")) return Collections.singletonList(threat.api);
            return null;
        });
        check(IthacaBastionAutoresolver.involvesBastion(withBastion)
                        && !IthacaBastionAutoresolver.involvesBastion(without),
                "Only battles with an Ithaca bastion use the bastion autoresolver");
        TreadmillCampaignPlugin plugin = new TreadmillCampaignPlugin();
        check(plugin.pickBattleAutoresolverPlugin(without) == null
                        && plugin.pickBattleAutoresolverPlugin(withBastion).plugin
                                instanceof IthacaBastionAutoresolver,
                "The campaign plugin supplies the bastion autoresolver only for bastion battles");
        IthacaBastionAutoresolver resolver = new IthacaBastionAutoresolver(withBastion);
        BattleAutoresolverPluginImpl.FleetMemberAutoresolveData data =
                new BattleAutoresolverPluginImpl.FleetMemberAutoresolveData();
        data.member = wall.api;
        data.strength = 100f;
        check(resolver.computeOutcomeForFleetMember(data, 0.1f, 100000f, false, false)
                        == BattleAutoresolverPluginImpl.FleetMemberBattleOutcome.UNSCATHED
                        && wall.resets == 1,
                "A bastion is always unscathed in autoresolve");
    }

    public static void main(String[] args) throws Exception {
        SectorAPI priorSector = Global.getSector();
        SettingsAPI priorSettings = Global.getSettings();
        FactoryAPI priorFactory = Global.getFactory();
        try {
            dwellerSeedsInflateAndDespawn();
            dronesClearAbortDespawnAndAvoidPlayer();
            feedingMassesSeeded();
            peregriniPatrols();
            legacyAviciPatrolsRetire();
            budaiFirstEntryGate();
            bastionAutoresolver();
            System.out.println("PASS: seeded patrols inflate within 1 LY, respawn identically, keep damaged "
                    + "fleets, drop killed seeds and top up; abort-despawn cleared; spawns clear of the "
                    + "player; feeding masses orbit their target; Peregrinus patrols hold around Cambra and end with it; legacy Avici patrols retire around battles; Budai's first-entry gate; "
                    + "bastions unscathed in autoresolve.");
        } finally {
            Global.setSector(priorSector);
            Global.setSettings(priorSettings);
            Global.setFactory(priorFactory);
        }
    }
}
