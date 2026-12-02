package chiefnavigator.quest;

import com.fs.starfarer.api.FactoryAPI;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.listeners.FleetEventListener;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberStatusAPI;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin.DerelictShipData;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.procgen.SalvageEntityGenDataSpec;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.ShipCondition;
import java.awt.Color;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONObject;
import org.lwjgl.util.vector.Vector2f;

/**
 * Giant or massive star vignette ambush: one Cerberus, Hound and pristine
 * Kite (S) formation per campaign, and exactly one pristine Kite (S) wreck
 * once the whole formation is destroyed.
 */
public final class SinniGiantAmbushRegression {
    interface Call { Object invoke(String name, Object[] args); }

    static <T> T mock(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),
                new Class<?>[] {type}, (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.equals("hashCode")) return System.identityHashCode(proxy);
                    if (name.equals("equals")) return proxy == args[0];
                    if (name.equals("toString")) return type.getSimpleName() + "@mock";
                    Object result = call.invoke(name, args == null ? new Object[0] : args);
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

    static final class Memory {
        final Map<String, Object> values = new HashMap<>();
        final MemoryAPI api = mock(MemoryAPI.class, (name, args) -> {
            if (name.equals("getBoolean")) return Boolean.TRUE.equals(values.get(args[0]));
            if (name.equals("get") || name.equals("getString")) return values.get(args[0]);
            if (name.equals("contains")) return values.containsKey(args[0]);
            if (name.equals("getKeys")) return values.keySet();
            if (name.equals("set")) values.put((String) args[0], args[1]);
            if (name.equals("unset")) values.remove(args[0]);
            return null;
        });
    }

    static final class Member {
        final String variant;
        int repairs;
        float cr = -1f;
        Object captain;
        final FleetMemberAPI api;

        Member(String variant) {
            this.variant = variant;
            FleetMemberStatusAPI status = mock(FleetMemberStatusAPI.class, (name, args) -> {
                if (name.equals("repairFully")) repairs++;
                return null;
            });
            RepairTrackerAPI tracker = mock(RepairTrackerAPI.class, (name, args) -> {
                if (name.equals("getMaxCR")) return 0.7f;
                if (name.equals("setCR")) cr = (Float) args[0];
                return null;
            });
            api = mock(FleetMemberAPI.class, (name, args) -> {
                if (name.equals("getStatus")) return status;
                if (name.equals("getRepairTracker")) return tracker;
                if (name.equals("setCaptain")) captain = args[0];
                return null;
            });
        }
    }

    static final class Fleet {
        final Memory memory = new Memory();
        final Vector2f location = new Vector2f();
        final List<Member> members = new ArrayList<>();
        final List<FleetEventListener> listeners = new ArrayList<>();
        final List<Object[]> assignments = new ArrayList<>();
        String id;
        String factionId;
        String name;
        Object flagship;
        Object commander;
        StarSystemAPI system;
        boolean empty;
        final CampaignFleetAPI api;

        Fleet(Fixture fixture, String factionId, String name) {
            this.factionId = factionId;
            this.name = name;
            FactionAPI faction = mock(FactionAPI.class, (n, a) ->
                    n.equals("createRandomPerson") ? mock(PersonAPI.class, (x, y) -> null) : null);
            FleetDataAPI data = mock(FleetDataAPI.class, (n, a) -> {
                if (n.equals("addFleetMember")) {
                    for (Member member : fixture.created) {
                        if (member.api == a[0]) members.add(member);
                    }
                }
                if (n.equals("setFlagship")) flagship = a[0];
                return null;
            });
            api = mock(CampaignFleetAPI.class, (n, a) -> {
                if (n.equals("getId")) return id;
                if (n.equals("setId")) id = (String) a[0];
                if (n.equals("getMemoryWithoutUpdate")) return memory.api;
                if (n.equals("getFaction")) return faction;
                if (n.equals("getFleetData")) return data;
                if (n.equals("setCommander")) commander = a[0];
                if (n.equals("getLocation")) return location;
                if (n.equals("setLocation")) location.set((Float) a[0], (Float) a[1]);
                if (n.equals("getFacing")) return 40f;
                if (n.equals("getContainingLocation")) return system;
                if (n.equals("addAssignment")) assignments.add(a);
                if (n.equals("addEventListener")) listeners.add((FleetEventListener) a[0]);
                if (n.equals("getEventListeners")) return listeners;
                if (n.equals("isEmpty")) return empty;
                return null;
            });
        }
    }

    static final class Wreck {
        final Memory memory = new Memory();
        final Set<String> tags = new HashSet<>();
        final Vector2f fixed = new Vector2f();
        final StatBonus detected = new StatBonus();
        DerelictShipData data;
        String id;
        String name;
        Boolean discoverable = Boolean.TRUE;
        Float profile = 1f;
        final CustomCampaignEntityAPI api;

        Wreck(DerelictShipData data, StarSystemAPI system) {
            this.data = data;
            DerelictShipEntityPlugin plugin = new DerelictShipEntityPlugin() {
                @Override public DerelictShipData getData() { return Wreck.this.data; }
            };
            api = mock(CustomCampaignEntityAPI.class, (n, a) -> {
                if (n.equals("getId")) return id;
                if (n.equals("setId")) id = (String) a[0];
                if (n.equals("setName")) name = (String) a[0];
                if (n.equals("getName")) return name;
                if (n.equals("getMemoryWithoutUpdate")) return memory.api;
                if (n.equals("getDetectedRangeMod")) return detected;
                if (n.equals("getCustomPlugin")) return plugin;
                if (n.equals("getCustomEntityType")) return Entities.WRECK;
                if (n.equals("getContainingLocation")) return system;
                if (n.equals("setFixedLocation")) fixed.set((Float) a[0], (Float) a[1]);
                if (n.equals("getLocation")) return fixed;
                if (n.equals("setDiscoverable")) discoverable = (Boolean) a[0];
                if (n.equals("setSensorProfile")) profile = (Float) a[0];
                if (n.equals("hasTag")) return tags.contains(a[0]);
                if (n.equals("getTags")) return tags;
                if (n.equals("addTag")) tags.add((String) a[0]);
                if (n.equals("isAlive")) return true;
                return null;
            });
        }
    }

    static final class Fixture {
        final Memory sector = new Memory();
        final Map<String, SectorEntityToken> entities = new HashMap<>();
        final List<Member> created = new ArrayList<>();
        final List<Fleet> fleets = new ArrayList<>();
        final List<Wreck> wrecks = new ArrayList<>();
        final Vector2f playerLocation = new Vector2f(1000, 2000);
        int factoryCalls;
        boolean failFactory;
        boolean noPlayerLocation;
        StarSystemAPI system;
        CampaignFleetAPI player;

        Fixture() throws Exception {
            system = mock(StarSystemAPI.class, (n, a) -> {
                if (n.equals("getId")) return "giant_test_system";
                if (n.equals("getEntityById")) return entities.get(a[0]);
                if (n.equals("addEntity")) {
                    for (Fleet fleet : fleets) {
                        if (fleet.api == a[0]) fleet.system = this.system;
                    }
                }
                if (n.equals("addCustomEntity")) {
                    Wreck wreck = new Wreck((DerelictShipData) a[4], this.system);
                    check(Entities.WRECK.equals(a[2]), "Reward must be a vanilla wreck entity");
                    check(Factions.NEUTRAL.equals(a[3]), "Reward wreck is neutral");
                    wrecks.add(wreck);
                    return wreck.api;
                }
                return null;
            });
            player = mock(CampaignFleetAPI.class, (n, a) -> {
                if (n.equals("isPlayerFleet")) return true;
                if (n.equals("getContainingLocation")) return system;
                if (n.equals("getLocation")) return noPlayerLocation ? null : playerLocation;
                if (n.equals("getFacing")) return 0f;
                if (n.equals("getId")) return "player";
                return null;
            });
            FactionAPI independent = mock(FactionAPI.class, (n, a) ->
                    n.equals("pickRandomShipName") ? "Pristine Test Kite" : null);
            Global.setSector(mock(SectorAPI.class, (n, a) -> {
                if (n.equals("getMemoryWithoutUpdate")) return sector.api;
                if (n.equals("getFaction")) return independent;
                if (n.equals("getPlayerFleet")) return player;
                if (n.equals("getStarSystems")) return List.of(system);
                return null;
            }));
            Global.setFactory(mock(FactoryAPI.class, (n, a) -> {
                factoryCalls++;
                if (failFactory) throw new IllegalStateException("Simulated missing variant");
                if (n.equals("createEmptyFleet")) {
                    Fleet fleet = new Fleet(this, (String) a[0], (String) a[1]);
                    fleets.add(fleet);
                    return fleet.api;
                }
                if (n.equals("createFleetMember")) {
                    Member member = new Member((String) a[1]);
                    created.add(member);
                    return member.api;
                }
                throw new AssertionError("Unexpected factory call " + n);
            }));
            // Vanilla Misc reads settings in its static initializer, so the
            // settings mock is installed before the salvage spec is built.
            SalvageEntityGenDataSpec[] spec = new SalvageEntityGenDataSpec[1];
            Global.setSettings(mock(SettingsAPI.class, (n, a) -> {
                if (n.equals("getSpec") && a[0] == SalvageEntityGenDataSpec.class
                        && Entities.WRECK.equals(a[1])) return spec[0];
                if (n.equals("getColor")) return Color.WHITE;
                return null;
            }));
            spec[0] = new SalvageEntityGenDataSpec(
                    new JSONObject().put("id", Entities.WRECK).put("stationRole", ""));
        }

        void complete(SinniSystemVignetteScript.Category category) {
            SinniVignetteRewards.onVignetteCompleted(category);
        }
    }

    static BattleAPI battle() {
        return mock(BattleAPI.class, (n, a) -> null);
    }

    static void spawnsOneFormation() throws Exception {
        Fixture fixture = new Fixture();
        fixture.complete(SinniSystemVignetteScript.Category.NEBULA);
        fixture.complete(SinniSystemVignetteScript.Category.MAIN_SEQUENCE);
        check(fixture.fleets.isEmpty(), "Other categories never spawn the giant-star ambush");

        fixture.complete(SinniSystemVignetteScript.Category.GIANT_STAR);
        check(fixture.fleets.size() == 1, "Completing the giant scene spawns exactly one formation");
        Fleet fleet = fixture.fleets.get(0);
        check(Factions.PIRATES.equals(fleet.factionId), "The formation flies pirate colors");
        check(SinniGiantAmbush.FLEET_ID.equals(fleet.id), "Fleet carries the owned id");
        List<String> variants = new ArrayList<>();
        for (Member member : fleet.members) variants.add(member.variant);
        check(variants.equals(List.of(SinniGiantAmbush.CERBERUS_VARIANT,
                        SinniGiantAmbush.HOUND_VARIANT, SinniGiantAmbush.KITE_VARIANT)),
                "Formation is a Cerberus, a Hound and a pristine Kite (S): " + variants);
        check("kite_original_Stock".equals(SinniGiantAmbush.KITE_VARIANT)
                        && "hound_d_pirates_Standard".equals(SinniGiantAmbush.HOUND_VARIANT)
                        && "cerberus_d_pirates_Standard".equals(SinniGiantAmbush.CERBERUS_VARIANT),
                "Vanilla variant ids are unchanged");
        check(fleet.flagship == fleet.members.get(0).api
                        && fleet.members.get(0).captain == fleet.commander
                        && fleet.commander != null,
                "The Cerberus is the flagship under the fleet commander");
        for (Member member : fleet.members) {
            check(member.repairs == 1 && member.cr == 0.7f, "Every ship starts repaired at max CR");
        }
        check(fleet.system == fixture.system, "Fleet is added to the player's system");
        float dx = fleet.location.x - fixture.playerLocation.x;
        float dy = fleet.location.y - fixture.playerLocation.y;
        check(Math.abs(Math.sqrt(dx * dx + dy * dy) - SinniGiantAmbush.SPAWN_DISTANCE) < 1f,
                "Fleet spawns 2400 units from the player");
        Map<String, Object> flags = fleet.memory.values;
        for (String flag : List.of(MemFlags.MEMORY_KEY_MAKE_HOSTILE,
                MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE,
                MemFlags.MEMORY_KEY_NO_REP_IMPACT, MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY,
                MemFlags.MEMORY_KEY_NO_JUMP, SinniGiantAmbush.FLEET_MARKER)) {
            check(Boolean.TRUE.equals(flags.get(flag)), "Fleet flag missing: " + flag);
        }
        check(fleet.assignments.size() == 1
                        && fleet.assignments.get(0)[0] == FleetAssignment.INTERCEPT
                        && fleet.assignments.get(0)[1] == fixture.player,
                "Fleet intercepts the player");
        check(fleet.listeners.size() == 1
                        && fleet.listeners.get(0) instanceof SinniGiantAmbush.DefeatListener,
                "Fleet carries one defeat listener");

        int calls = fixture.factoryCalls;
        for (int i = 0; i < 50; i++) {
            fixture.complete(SinniSystemVignetteScript.Category.GIANT_STAR);
        }
        check(fixture.fleets.size() == 1 && fixture.factoryCalls == calls,
                "Repeated completion never spawns a second formation");
    }

    static void rewardsOnePristineKite() throws Exception {
        Fixture fixture = new Fixture();
        fixture.complete(SinniSystemVignetteScript.Category.GIANT_STAR);
        Fleet fleet = fixture.fleets.get(0);
        FleetEventListener listener = fleet.listeners.get(0);
        fleet.location.set(-300, 450);

        listener.reportBattleOccurred(fleet.api, fixture.player, battle());
        check(fixture.wrecks.isEmpty(), "No wreck while any of the formation survives");
        listener.reportFleetDespawnedToListener(fleet.api, FleetDespawnReason.OTHER, null);
        check(fixture.wrecks.isEmpty(), "Despawning for another reason gives no wreck");

        fleet.empty = true;
        listener.reportBattleOccurred(fleet.api, fixture.player, battle());
        check(fixture.wrecks.size() == 1, "Destroying the formation leaves one wreck");
        Wreck wreck = fixture.wrecks.get(0);
        check(SinniGiantAmbush.WRECK_ID.equals(wreck.id)
                        && Boolean.TRUE.equals(wreck.memory.values.get(SinniGiantAmbush.WRECK_MARKER)),
                "Wreck carries the owned id and marker");
        check(wreck.data.ship.condition == ShipCondition.PRISTINE
                        && SinniGiantAmbush.KITE_VARIANT.equals(wreck.data.ship.variantId),
                "Wreck is a pristine Kite (S)");
        check("Pristine Kite (S) Wreck".equals(wreck.name), "Wreck keeps the old reward name");
        check(wreck.fixed.x == -300f && wreck.fixed.y == 450f, "Wreck sits where the formation died");
        check(wreck.discoverable == null && wreck.profile == null,
                "Wreck is visible right away");

        listener.reportFleetDespawnedToListener(fleet.api, FleetDespawnReason.DESTROYED_BY_BATTLE, null);
        for (int i = 0; i < 50; i++) {
            listener.reportBattleOccurred(fleet.api, fixture.player, battle());
        }
        fixture.complete(SinniSystemVignetteScript.Category.GIANT_STAR);
        check(fixture.wrecks.size() == 1 && fixture.fleets.size() == 1,
                "Repeated callbacks and completions never add a second wreck or formation");
    }

    static void despawnCallbackAlsoRewards() throws Exception {
        Fixture fixture = new Fixture();
        fixture.complete(SinniSystemVignetteScript.Category.GIANT_STAR);
        Fleet fleet = fixture.fleets.get(0);
        fleet.empty = true;
        fleet.listeners.get(0).reportFleetDespawnedToListener(
                fleet.api, FleetDespawnReason.DESTROYED_BY_BATTLE, null);
        check(fixture.wrecks.size() == 1, "A destroyed-by-battle despawn also leaves the wreck");
    }

    static void factoryFailureNeverRetries() throws Exception {
        Fixture fixture = new Fixture();
        fixture.failFactory = true;
        fixture.complete(SinniSystemVignetteScript.Category.GIANT_STAR);
        check(fixture.factoryCalls == 1, "One attempt reaches the factory");
        check(Boolean.TRUE.equals(fixture.sector.values.get(SinniGiantAmbush.SPAWNED))
                        && Boolean.TRUE.equals(fixture.sector.values.get(SinniGiantAmbush.INVALID)),
                "A failed spawn is committed and marked invalid");
        fixture.failFactory = false;
        fixture.complete(SinniSystemVignetteScript.Category.GIANT_STAR);
        check(fixture.factoryCalls == 1 && fixture.fleets.isEmpty(), "A failed spawn never retries");
    }

    static void claimedIdNeverSpawns() throws Exception {
        Fixture fixture = new Fixture();
        fixture.entities.put(SinniGiantAmbush.FLEET_ID,
                mock(SectorEntityToken.class, (n, a) -> null));
        fixture.complete(SinniSystemVignetteScript.Category.GIANT_STAR);
        check(fixture.factoryCalls == 0 && fixture.fleets.isEmpty(),
                "An already claimed fleet id blocks the spawn without touching the factory");
    }

    static void missingPlayerPositionNeverThrows() throws Exception {
        Fixture fixture = new Fixture();
        fixture.noPlayerLocation = true;
        fixture.complete(SinniSystemVignetteScript.Category.GIANT_STAR);
        check(fixture.factoryCalls == 0 && fixture.fleets.isEmpty()
                        && Boolean.TRUE.equals(fixture.sector.values.get(SinniGiantAmbush.INVALID)),
                "A player fleet without a position is refused without throwing");
    }

    public static void main(String[] args) throws Exception {
        missingPlayerPositionNeverThrows();
        spawnsOneFormation();
        rewardsOnePristineKite();
        despawnCallbackAlsoRewards();
        factoryFailureNeverRetries();
        claimedIdNeverSpawns();
        System.out.println("Sinni giant-star ambush passed: one Cerberus/Hound/pristine Kite formation, "
                + "one pristine Kite (S) wreck after defeat, no retries.");
    }
}
