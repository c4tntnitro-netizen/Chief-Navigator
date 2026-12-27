package chiefnavigator.quest;

import chiefnavigator.campaign.PagasaeCloudDeckPlugin;
import chiefnavigator.campaign.SanzuCloudDecks;
import chiefnavigator.campaign.SilentWakeFlowEntityPlugin;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.campaign.rules.RulesAPI;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.mission.FleetSide;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.json.JSONObject;
import org.lwjgl.util.vector.Vector2f;

/**
 * The Expeditionary Comm Relays, the encrypted sample and Sinni's
 * decryption; anchored jumps on Communications Fleets and at Cambra Peregrini;
 * Sinni's intercepts; Sanzu's cloud decks; and the shipyard's map icon, with
 * the entity data read by the game's own loader.
 */
public final class HefCommsRegression {
    static int checks;

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    static <T> T mock(Class<T> type, HefBattleEventRegression.Call call) {
        return HefBattleEventRegression.mock(type, call);
    }

    static final Map<String, SectorEntityToken> entities = new LinkedHashMap<>();
    static final List<String> orbits = new ArrayList<>();
    static final List<CampaignFleetAPI> fleets = new ArrayList<>();
    static final List<com.fs.starfarer.api.EveryFrameScript> scripts = new ArrayList<>();
    /** The game's own memory class: the ! marker depends on its required keys. */
    static final MemoryAPI sector = new com.fs.starfarer.campaign.rules.Memory();
    static final List<StarSystemAPI> systems = new ArrayList<>();
    static float samples;
    static boolean hefHostile;
    static BattleAPI playerBattle;

    static StarSystemAPI system(String id) {
        MemoryAPI memory = new com.fs.starfarer.campaign.rules.Memory();
        memory.set(authoredMarker(), true);
        SectorEntityToken center = mock(SectorEntityToken.class, (n, a) -> null);
        return mock(StarSystemAPI.class, (n, a) -> {
            switch (n) {
                case "getId": case "getOptionalUniqueId": return id;
                case "getMemoryWithoutUpdate": return memory;
                case "getCenter": return center;
                case "getFleets": return fleets;
                case "getScripts": return scripts;
                case "addScript": scripts.add((com.fs.starfarer.api.EveryFrameScript) a[0]); break;
                case "getLocation": return new Vector2f();
                case "getEntityById": return entities.get(a[0]);
                case "removeEntity": entities.remove(((SectorEntityToken) a[0]).getId()); return null;
                case "addCustomEntity": {
                    SectorEntityToken created = entity((String) a[0], a[2] + "|" + a[3]);
                    if (a.length > 4 && com.fs.starfarer.api.impl.campaign.ids.Entities.EXPLOSION.equals(a[2])) {
                        created.getMemoryWithoutUpdate().set("$testExplosion", a[4]);
                    }
                    return created;
                }
            }
            return null;
        });
    }

    static String authoredMarker() {
        try {
            java.lang.reflect.Field marker = OdysseyExpanseSystem.class.getDeclaredField("AUTHORED_SYSTEM_MARKER");
            marker.setAccessible(true);
            return (String) marker.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    static SectorEntityToken entity(String id, String kind) {
        MemoryAPI memory = new com.fs.starfarer.campaign.rules.Memory();
        StarSystemAPI[] home = {systems.isEmpty() ? null : systems.get(0)};
        SectorEntityToken token = mock(CustomCampaignEntityAPI.class, (n, a) -> {
            switch (n) {
                case "getId": return id;
                case "getMemoryWithoutUpdate": return memory;
                case "getContainingLocation": return home[0];
                case "getLocation": return new Vector2f(3000f, 3000f);
                case "setCircularOrbitPointingDown": orbits.add(kind + "@" + a[2]);
            }
            return null;
        });
        entities.put(id, token);
        return token;
    }

    static CampaignFleetAPI fleet(Map<String, Object> memoryValues, FactionAPI faction, BattleAPI[] battle) {
        MemoryAPI memory = new com.fs.starfarer.campaign.rules.Memory();
        FleetDataAPI data = mock(FleetDataAPI.class, (n, a) ->
                n.equals("getMembersListCopy") ? new ArrayList<>() : null);
        memoryValues.forEach((key, value) -> memory.set(key, value));
        return mock(CampaignFleetAPI.class, (n, a) -> {
            switch (n) {
                case "getMemoryWithoutUpdate": return memory;
                case "getFaction": return faction;
                case "getFleetData": return data;
                case "isAlive": return true;
                case "getBattle": return battle == null ? null : battle[0];
            }
            return null;
        });
    }

    static boolean marked(SectorEntityToken token) {
        return token.getMemoryWithoutUpdate().getBoolean(MemFlags.ENTITY_MISSION_IMPORTANT);
    }

    public static void main(String[] args) throws Exception {
        installSettings();
        CargoAPI cargo = mock(CargoAPI.class, (n, a) -> {
            boolean sample = a.length > 1 && a[1] instanceof SpecialItemData
                    && HefCommsRelays.SAMPLE_ID.equals(((SpecialItemData) a[1]).getId());
            if (n.equals("getQuantity")) return sample ? samples : 0f;
            if (n.equals("addSpecial")) samples += (Float) a[1];
            if (n.equals("removeItems") && sample) samples -= (Float) a[2];
            return null;
        });
        FleetDataAPI data = mock(FleetDataAPI.class, (n, a) ->
                n.equals("getMembersListCopy") ? new ArrayList<>() : null);
        List<SectorEntityToken> anchors = new ArrayList<>();
        LocationAPI location = mock(LocationAPI.class, (n, a) ->
                n.equals("getJumpPoints") ? anchors :
                n.equals("getPlanets") || n.equals("getFleets") ? new ArrayList<>() : null);
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (n, a) -> {
            switch (n) {
                case "getCargo": return cargo;
                case "getBattle": return playerBattle;
                case "getFleetData": return data;
                case "getContainingLocation": return location;
                case "getLocation": return new Vector2f();
                case "isPlayerFleet": return true;
            }
            return null;
        });
        FactionAPI hef = mock(FactionAPI.class, (n, a) -> n.equals("getId") ? HegemonyExpeditionFaction.ID
                : n.equals("isHostileTo") ? (Object) hefHostile : null);
        FactionAPI tfp = mock(FactionAPI.class, (n, a) -> n.equals("getId") ? PeregriniFleets.TEMPLATE_FACTION : null);
        Global.setSector(mock(SectorAPI.class, (n, a) -> {
            switch (n) {
                case "getMemoryWithoutUpdate": return sector;
                case "getRules": return mock(RulesAPI.class, (m, b) -> m.equals("getAllMatching") ? List.of() : null);
                case "getPlayerFleet": return player;
                case "getStarSystems": return new ArrayList<>(systems);
                case "getFaction": return HegemonyExpeditionFaction.ID.equals(a[0]) ? hef : tfp;
            }
            return null;
        }));
        StarSystemAPI alpha = system(OdysseyExpanseSystem.SYSTEM_ID);
        systems.add(alpha);

        relays(alpha);
        guaranteedJumps(player, hef, tfp, anchors);
        sample(alpha);
        rules();
        data();
        clouds();
        System.out.println("PASS HefCommsRegression (" + checks + " checks)");
    }

    static void installSettings() {
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n, a) ->
                n.equals("getColor") ? java.awt.Color.WHITE : null));
    }

    static void relays(StarSystemAPI alpha) {
        HefCommsRelays.maintain(alpha);
        List<SectorEntityToken> relays = HefCommsRelays.findRelays(alpha);
        check(relays.size() == 1 && orbits.size() == 1, "The Odyssey Expanse gets one relay: " + orbits);
        check(orbits.get(0).startsWith(HefCommsRelays.RELAY_TYPE + "|" + HegemonyExpeditionFaction.ID),
                "It belongs to the HEF: " + orbits);
        check(marked(relays.get(0)), "It carries the ! marker");
        check(scripts.size() == 1 && HefCommsRelays.PATROL_KEY.equals(((OrionSeededPatrols) scripts.get(0)).getKey()),
                "One guard manager");
        for (int i = 0; i < 20; i++) HefCommsRelays.maintain(alpha);
        check(orbits.size() == 1 && scripts.size() == 1, "Later passes build nothing more");
        StarSystemAPI pagasae = system(OdysseyExpanseSystem.PAGASAE_ID);
        for (int i = 0; i < 3; i++) HefCommsRelays.maintainPagasae(pagasae);
        check(orbits.size() == 2 && scripts.size() == 2 && entities.containsKey("chief_navigator_hef_relay_pagasae")
                && HefCommsRelays.PAGASAE_PATROL_KEY.equals(((OrionSeededPatrols) scripts.get(1)).getKey()),
                "Pagasae gets its own relay and guard, once: " + orbits);
        // The mock systems share one entity list; a second Odyssey Expanse relay stands in for an earlier save.
        entities.remove("chief_navigator_hef_relay_pagasae");
        entity("chief_navigator_hef_relay_1", HefCommsRelays.RELAY_TYPE);
        relays = HefCommsRelays.findRelays(alpha);
        check(relays.size() == 2, "A save that already has two in the Odyssey Expanse keeps both");

        CampaignFleetAPI first = fleet(Map.of(HefCommsRelays.GUARD_KEY, relays.get(0).getId()), null, null);
        CampaignFleetAPI second = fleet(Map.of(), null, null);
        fleets.add(first);
        fleets.add(second);
        check(HefCommsRelays.pickRelay(alpha, second) == relays.get(1), "A new guard takes the unguarded relay");
        check(HefCommsRelays.pickRelay(alpha, first) == relays.get(0), "A fleet does not count as its own rival");
        // Vanilla's sniffer check reaches 750 units, so a guard 900 out leaves a way in.
        check(Math.abs(HefCommsRelays.ALPHA_ORBIT[1] - Math.hypot(6500, 4800)) > 1500f,
                "The relay keeps clear of the forward base");
        for (float world : new float[] {2100f, 3800f, 7200f, 9600f, 12800f, 15100f}) {
            check(Math.abs(HefCommsRelays.PAGASAE_ORBIT[1] - world) > 1500f, "and of Pagasae's worlds");
        }
    }

    static BattleAPI battle(CampaignFleetAPI... enemies) {
        return mock(BattleAPI.class, (n, a) ->
                n.equals("getNonPlayerSide") ? new ArrayList<>(Arrays.asList(enemies)) : null);
    }

    static void guaranteedJumps(CampaignFleetAPI player, FactionAPI hef, FactionAPI tfp,
            List<SectorEntityToken> anchors) {
        // Not hostile, first fight, open space: an ordinary HEF fleet brings nobody.
        hefHostile = false;
        BattleAPI ordinary = battle(fleet(Map.of(), hef, null));
        check(!HefBattleReinforcements.isAlwaysReinforced(ordinary), "Ordinary HEF fleets roll as before");
        check(!PeregriniTransverseJump.upcoming(ordinary, player).isPossible(), "and cannot jump while not hostile");

        BattleAPI comms = battle(fleet(Map.of(HefCommsRelays.GUARD_KEY, "x"), hef, null));
        check(!PeregriniTransverseJump.upcoming(comms, player).isPossible(),
                "A Communications Fleet cannot summon the debut in open space");
        Vector2f position = new Vector2f(2000f, 0f);
        anchors.add(mock(SectorEntityToken.class, (n, a) -> n.equals("getLocation") ? position : null));
        PeregriniTransverseJump.Odds odds = PeregriniTransverseJump.upcoming(comms, player);
        check(odds.chance == 1f && odds.debut, "A Communications Fleet gets the debut at the anchor boundary");
        jumpTiming(comms, true, false);
        sector.set(PeregriniTransverseJump.DEBUT_JUMPED, true);
        jumpTiming(battle(fleet(Map.of(HefCommsRelays.GUARD_KEY, "x"), hef, null)), false, false);
        jumpTiming(battle(fleet(Map.of(HefCommsRelays.GUARD_KEY, "x"), hef, null)), false, true);
        hefHostile = true;
        for (int fight = 1; fight < 30; fight++) {
            odds = PeregriniTransverseJump.oddsFor(comms, player, fight);
            check(odds.chance == 1f && !odds.debut, "Every later fight too");
        }
        position.x = 2001f;
        check(!PeregriniTransverseJump.oddsFor(comms, player, 9).isPossible(),
                "Later Communications Fleet battles also need an anchor");
        check(HefBattleReinforcements.planStrike(comms, player) == null, "It adds no strike group of its own");

        // Cambra Peregrini: both, whatever the standing.
        StarSystemAPI pagasae = system(OdysseyExpanseSystem.PAGASAE_ID);
        systems.add(pagasae);
        OdysseyExpanseSystem.invalidateSystemLookupCache();
        SectorEntityToken cambra = entity(HefSiteDefense.CAMBRA_ID, "cambra");
        BattleAPI[] current = new BattleAPI[1];
        CampaignFleetAPI defenders = fleet(Map.of(), tfp, current);
        cambra.getMemoryWithoutUpdate().set(HefSiteDefense.DEFENDERS, defenders);
        BattleAPI siege = battle(defenders);
        current[0] = siege;
        for (boolean hostile : new boolean[] {true, false}) {
            hefHostile = hostile;
            check(HefBattleReinforcements.isCambraBattle(siege) && !HefBattleReinforcements.isCambraBattle(comms),
                    "Only Cambra's own defenders make it the Cambra fight");
            position.x = 2000f;
            check(PeregriniTransverseJump.upcoming(siege, player).chance == 1f, "Cambra gets an anchored jump-in");
            position.x = 2001f;
            check(!PeregriniTransverseJump.upcoming(siege, player).isPossible(),
                    "Cambra cannot summon a jump-in beyond the anchor boundary");
            HefBattleReinforcements.StrikePlan plan = HefBattleReinforcements.planStrike(siege, player);
            check(plan != null && plan.dragons == HefBattleReinforcements.MAX_DRAGONS
                    && plan.firstWaveAt == HefBattleReinforcements.STRIKE_FIRST_WAVE_MIN
                    && plan.sourceName.equals(HefSiteDefense.CAMBRA_NAME), "and the full strike group, as early as it comes");
        }
        hefHostile = true;
        position.x = 2000f;
        cambra.getMemoryWithoutUpdate().set(HefSiteDefense.DEFEATED, true);
        check(!HefBattleReinforcements.isAlwaysReinforced(comms)
                && !PeregriniTransverseJump.oddsFor(comms, player, 9).isPossible(),
                "With Cambra Peregrini fallen nobody jumps in");
        entities.remove(HefSiteDefense.CAMBRA_ID);
        anchors.clear();
        systems.remove(pagasae);
        OdysseyExpanseSystem.invalidateSystemLookupCache();
    }

    /** Empty deployment frames must never start a jump. Stop before fleet generation. */
    static void jumpTiming(BattleAPI battle, boolean debut, boolean losing) {
        playerBattle = battle;
        int[] warnings = {0};
        boolean[] paused = {true};
        CombatUIAPI ui = mock(CombatUIAPI.class, (n, a) -> {
            if (n.equals("addMessage")) warnings[0]++;
            return null;
        });
        var enemy = new HefChatterRegression.Side();
        var player = new HefChatterRegression.Side();
        enemy.deployed.add(HefChatterRegression.ship("Escort", 15f, "eagle", false));
        Map<String, Object> custom = new HashMap<>();
        float[] clock = {0f};
        CombatEngineAPI engine = mock(CombatEngineAPI.class, (n, a) -> {
            switch (n) {
                case "isInCampaign": return true;
                case "isPaused": return paused[0];
                case "getFleetManager": return a[0] == FleetSide.ENEMY ? enemy.manager : player.manager;
                case "getCustomData": return custom;
                case "getTotalElapsedTime": return clock[0];
                case "getCombatUI": return ui;
                case "getShips": return new ArrayList<ShipAPI>();
                case "removePlugin": throw new AssertionError("Jump ended before the scheduled time");
            }
            return null;
        });
        PeregriniTransverseJump plugin = new PeregriniTransverseJump();
        plugin.init(engine);
        plugin.advance(150f, List.of());
        paused[0] = false;
        plugin.advance(0.25f, List.of());
        if (losing) {
            enemy.destroyed.add(HefChatterRegression.ship("Lost", 10f, "eagle", false));
            clock[0] = 0.5f;
            plugin.advance(0.5f, List.of());
            check(warnings[0] == 1, "40% HEF losses immediately start the warning before the timer");
            plugin.advance(4.75f, List.of());
            check(warnings[0] == 1, "An early jump also gives five seconds of notice");
            PeregriniMusic.release();
            playerBattle = null;
            return;
        }
        plugin.advance(54.5f, List.of());
        check(warnings[0] == 0, "Paused time and empty deployment do not advance the warning");
        int ticks = 219;
        while (warnings[0] == 0 && ticks < 460) {
            plugin.advance(0.25f, List.of());
            ticks++;
        }
        check(warnings[0] == 1 && (!debut || ticks == 220),
                "Five-second warning for the debut at 60s and later jumps at 60–120s");
        plugin.advance(4.5f, List.of());
        plugin.advance(0.125f, List.of());
        check(warnings[0] == 1, "Empty battlefield does not cut short the warning");
        PeregriniMusic.release();
        playerBattle = null;
    }

    static void sample(StarSystemAPI alpha) {
        SectorEntityToken relay = HefCommsRelays.findRelays(alpha).get(0);
        SectorEntityToken vanilla = entity("some_other_relay", "comm_relay");
        check(!HefCommsRelays.canSample(vanilla) && !HefCommsRelays.takeSample(vanilla),
                "Other relays hold no HEF traffic");
        HefCommsRelays.reconcileLegacySample();
        check(!HefCommsRelays.isEncryptionBroken(), "Fresh saves still need a sample");
        com.fs.starfarer.api.util.Misc.makeImportant(fleets.get(0), "chief_navigator_hef_comms");
        check(HefCommsRelays.canSample(relay) && HefCommsRelays.takeSample(relay) && samples == 0f && HefCommsRelays.isEncryptionBroken(),
                "The first relay unlocks intercepts without physical cargo");
        for (SectorEntityToken each : HefCommsRelays.findRelays(alpha)) check(!marked(each), "Relay markers go");
        check(!marked(fleets.get(0)), "Guard markers go");
        check(!HefCommsRelays.takeSample(HefCommsRelays.findRelays(alpha).get(1)) && samples == 0f,
                "A second relay adds no duplicate");
        HefCommsRelays.maintain(alpha);
        check(!marked(relay), "Upkeep does not bring the markers back");
        sector.unset(HefCommsRelays.ENCRYPTION_BROKEN);
        samples = 1f;
        HefCommsRelays.reconcileLegacySample();
        HefCommsRelays.reconcileLegacySample();
        check(samples == 0f && HefCommsRelays.isEncryptionBroken() && !HefCommsRelays.canSample(relay),
                "Loading an old save consumes the pending sample exactly once");
        sector.unset(HefCommsRelays.ENCRYPTION_BROKEN);
        HefCommsRelays.reconcileLegacySample();
        check(HefCommsRelays.isEncryptionBroken(), "A stored sample also unlocks the cipher");

        sector.set(HegemonyExpeditionQuest.DEFEATED, true);
        check(HefCommsRelays.isOver() && !HefCommsRelays.wantsMarkers(), "A destroyed HEF sends no more guards");
        sector.unset(HegemonyExpeditionQuest.DEFEATED);
    }

    static JSONObject gameJson(String text) throws Exception {
        for (Method m : Class.forName("com.fs.starfarer.loading.LoadingUtils").getMethods()) {
            if (m.getReturnType() == JSONObject.class && Arrays.equals(m.getParameterTypes(),
                    new Class<?>[] {String.class, InputStream.class})) {
                return (JSONObject) m.invoke(null, "test",
                        new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
            }
        }
        throw new AssertionError("The game's JSON loader was not found");
    }

    static void rules() throws Exception {
        Map<String, List<String>> rules = DialoguePortraitCoverageRegression.readRules(
                Files.readString(Path.of("data/campaign/rules.csv")));
        String core = Files.readString(corePath("data/campaign/rules.csv"), StandardCharsets.ISO_8859_1);
        List<String> option = rules.get("chiefNavigatorHefRelayOption");
        check(option.get(1).equals("COB_AddOptions") && option.get(2).contains(HefCommsRelays.RELAY_KEY)
                && option.get(2).contains("canSample") && option.get(5).contains("Extract comms sample"),
                "The relay offers the sample while the player needs one");
        for (String row : new String[] {"chiefNavigatorHefRelayBlocked", "chiefNavigatorHefRelayBlocked2"}) {
            check(rules.get(row).get(1).equals("COB_DisableIndividualOptions")
                    && rules.get(row).get(2).contains("FleetNearbyAndAware")
                    && rules.get(row).get(3).equals("SetEnabled chief_navigator_hef_relay_extract false"),
                    "A fleet tracking the player blocks it: " + row);
        }
        check(rules.get("chiefNavigatorHefRelayExtract").get(3).startsWith("ChiefNavigatorPeopleCMD show sinni\nChiefNavigatorHefCommsCMD takeSample\nFireAll COB_AddOptions"),
                "Taking it returns to the relay's menu");
        check(core.contains("FactionFleetNearbyAndAware $faction.id score:100"), "Vanilla blocks a detected player");
        List<String> extract = rules.get("chiefNavigatorHefRelayExtract");
        String scene = Files.readString(Path.of("dialogue/sinni_hef_comms.ink")).replace("\r\n", "\n");
        check(extract.get(2).contains("canSample") && extract.get(4).contains("Sinni fiddles with her datapad")
                && scene.contains(extract.get(4).replace("\r\n", "\n")), "Sinni deciphers the sample on the spot");
        check(rules.keySet().stream().noneMatch(id -> id.startsWith("chiefNavigatorKleonRelay")
                || id.startsWith("chiefNavigatorHefCommsMenelaus") || id.equals("chiefNavigatorHefQuestKleonSample")),
                "The relay has no station handoff");
        String items = Files.readString(Path.of("data/campaign/special_items.csv"));
        String row = items.lines().filter(l -> l.contains("," + HefCommsRelays.SAMPLE_ID + ",")).findFirst().orElse("");
        check(row.contains("mission_item") && row.contains("no_drop") && row.contains("no_sell"),
                "The sample cannot be dropped or sold");
    }

    static Path corePath(String name) {
        for (Path p = Path.of("").toAbsolutePath(); p != null; p = p.getParent()) {
            Path core = p.resolve("starsector-core").resolve(name);
            if (Files.isRegularFile(core)) return core;
        }
        throw new AssertionError("starsector-core/" + name + " was not found");
    }

    /** Core and mod definitions merged and loaded by the game's own code. */
    static void data() throws Exception {
        JSONObject settings = gameJson(Files.readString(corePath("data/config/settings.json"), StandardCharsets.ISO_8859_1));
        for (java.lang.reflect.Field field : Class.forName("com.fs.starfarer.settings.StarfarerSettings").getDeclaredFields()) {
            if (field.getType() != JSONObject.class) continue;
            field.setAccessible(true);
            field.set(null, settings);
        }
        JSONObject mod = gameJson(Files.readString(Path.of("data/config/custom_entities.json")));
        JSONObject core = gameJson(Files.readString(corePath("data/config/custom_entities.json"), StandardCharsets.ISO_8859_1));
        Method merge = null;
        for (Method m : Class.forName("com.fs.starfarer.loading.LoadingUtils").getDeclaredMethods()) {
            if (Arrays.equals(m.getParameterTypes(), new Class<?>[] {JSONObject.class, JSONObject.class, Set.class, String.class})) merge = m;
        }
        merge.setAccessible(true);
        merge.invoke(null, core, mod, new HashSet<String>(), null);
        java.lang.reflect.Constructor<?> load = Class.forName("com.fs.starfarer.loading.specs.I")
                .getConstructor(String.class, JSONObject.class);
        CustomEntitySpecAPI dock = (CustomEntitySpecAPI) load.newInstance("orbital_dockyard", core.getJSONObject("orbital_dockyard"));
        check(!flag(dock, "isScaleIconSizeBasedOnDefaultRadius"), "The shipyard's map icon ignores its clickable radius");
        check(dock.getIconWidth() == 24f && dock.getDefaultRadius() == 50f && "Orbital Dockyard".equals(dock.getDefaultName())
                && dock.getSpriteName().equals("graphics/stations/station_side06.png"), "The rest of vanilla's dockyard is intact");
        JSONObject relay = core.getJSONObject(HefCommsRelays.RELAY_TYPE);
        check(core.has(relay.getString("baseId")) && relay.getJSONArray("tags").toString().contains("comm_relay")
                && relay.getJSONArray("tags").toString().contains("story_critical")
                && relay.getJSONArray("tags").toString().contains("objective"), "The relay is a vanilla objective that cannot be scrapped");
    }

    static boolean flag(Object target, String method) throws Exception {
        Method m = target.getClass().getMethod(method);
        m.setAccessible(true);
        return (Boolean) m.invoke(target);
    }

    static void clouds() throws Exception {
        JSONObject specs = gameJson(Files.readString(Path.of("data/config/custom_entities.json")));
        JSONObject spec = specs.getJSONObject("chief_navigator_silent_wake_flow");
        check(spec.getString("pluginClass").equals(SilentWakeFlowEntityPlugin.class.getName())
                && spec.getJSONArray("layers").getString(0).equals("TERRAIN_1")
                && spec.getJSONArray("layers").getString(3).equals("ABOVE"), "Sanzu's river draws under everything and over it");
        check(specs.getJSONObject(PagasaeCloudDecks.VISUAL_ID).getString("pluginClass")
                .equals(PagasaeCloudDeckPlugin.class.getName()), "A save with Pagasae's old decks still loads");
        check(CampaignEngineLayers.ABOVE.ordinal() > CampaignEngineLayers.FLEETS.ordinal(), "Fleets fly under the sky");
        for (String deck : new String[] {"floor", "billows", "sky"}) {
            java.awt.image.BufferedImage image = ImageIO.read(new File("graphics/campaign/sanzu_clouds/" + deck + ".png"));
            check(image.getWidth() == 1024 && image.getHeight() == 1024, deck + " is a mipmapped power of two");
            check(image.getColorModel().hasAlpha() == !deck.equals("floor"), deck + " opacity");
        }
        check(ImageIO.read(new File(SanzuCloudDecks.BACKGROUND)).getWidth() == 2048, "The battle background exists");

        Method scale = SanzuCloudDecks.class.getDeclaredMethod("scale", float.class, float.class);
        scale.setAccessible(true);
        float floor = (Float) scale.invoke(null, 1500f, 1900f), sky = (Float) scale.invoke(null, -420f, 1900f);
        check(floor > 1.5f && sky < 1f && sky > 0.35f, "The floor slides slower than the map, the sky faster");
        check((Float) scale.invoke(null, 1500f, 6000f) < floor, "Zooming out flattens the depth, as height would");
        check((Float) scale.invoke(null, -420f, 100f) == 0.35f && (Float) scale.invoke(null, 0f, 1900f) == 1f,
                "The sky never passes through the camera");
    }
}
