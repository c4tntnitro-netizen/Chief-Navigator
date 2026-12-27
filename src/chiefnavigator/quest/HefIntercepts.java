package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.mission.FleetSide;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * HEF combat chatter that Sinni intercepts after extracting a relay sample
 * (HefCommsRelays). Lines live in rules.csv under ChiefNavigatorHefChatter, by event;
 * an event with no lines says nothing. A ship's line is spoken under its name, the
 * Long-Range Strike Group's under its squadron's. PeregriniChatter handles the
 * task force's two open hails independently of the relay key.
 *
 * Added on a battle's first frame (PeregriniTransverseJump.decide) to battles against the
 * HEF or Task Force Peregrinus. Checks deployments and HEF events every two seconds. The reinforcement
 * events are reported by the code that sends them. Admiral Voss has his own plugin
 * (VossChatter), behind the same key.
 */
public final class HefIntercepts extends BaseEveryFrameCombatPlugin {
    static final String TRIGGER = "ChiefNavigatorHefChatter";
    static final String SQUADRONS = "squadron_names";
    static final String LRSS_ARRIVAL = "lrss_arrival";
    static final String LRSS_ATTACK = "lrss_attack";
    static final String LRSS_DEPARTURE = "lrss_departure";
    static final String COMBAT = "hef_combat";
    static final String LRSS_INCOMING = "hef_lrss_incoming";
    static final String REINFORCEMENTS = "hef_reinforcements_incoming";
    static final String QSHIP = "hef_qship_reveal";
    static final String REINFORCEMENT_FAILURE = "hef_reinforcement_failure";
    static final String DESPERATION = "hef_desperation";
    static final String DESTROYED = "hef_destroyed";
    static final String DEFAULT_SPEAKER = "HEF";

    private static final String ENGINE_KEY = "chief_navigator_hef_intercepts";
    private static final float CHECK_INTERVAL = 2f;
    /** Seconds between ordinary lines, and the silence each one waits for. */
    private static final float AMBIENT_MIN = 25f;
    private static final float AMBIENT_MAX = 45f;
    private static final float AMBIENT_QUIET = 6f;
    /** Lost ships speak at most this often, so a collapsing line does not flood the log. */
    private static final float DESTROYED_GAP = 12f;

    private final CombatEngineAPI engine;
    private final HefChatter chatter;
    private final PeregriniChatter peregrini;
    private final boolean hearHef;
    /** The strike group's callsign for this battle. */
    private final String squadron;
    /** Voss speaks for himself. */
    private final FleetMemberAPI vossFlagship;
    private final Set<FleetMemberAPI> lost =
            Collections.newSetFromMap(new IdentityHashMap<FleetMemberAPI, Boolean>());
    private List<ShipAPI> jumpedIn;
    private float elapsed = 0f;
    private float nextCheck = CHECK_INTERVAL;
    private float nextAmbient = 8f;
    private float nextDestroyed = 0f;

    HefIntercepts(CombatEngineAPI engine, Map<String, List<String>> lines, FleetMemberAPI vossFlagship,
            BattleAPI battle, boolean hearHef) {
        this.engine = engine;
        this.chatter = new HefChatter(engine, lines);
        this.hearHef = hearHef;
        this.peregrini = new PeregriniChatter(battle, chatter);
        this.vossFlagship = vossFlagship;
        this.squadron = squadronName();
    }

    /** The relay cipher is available and Sinni is aboard to listen. */
    static boolean canHear(CampaignFleetAPI player) {
        return HefCommsRelays.isEncryptionBroken() && SinniSystemVignetteScript.isSinniInFleet(player);
    }

    static void addIfNeeded(CombatEngineAPI engine, BattleAPI battle, CampaignFleetAPI player) {
        if (!HefBattleReinforcements.hasHefEnemy(battle) || engine.getCustomData() == null
                || engine.getCustomData().containsKey(ENGINE_KEY)) return;
        boolean decoded = canHear(player);
        Map<String, List<String>> lines = HefChatter.load(PeregriniChatter.TRIGGER);
        if (decoded) lines.putAll(HefChatter.load(TRIGGER));
        if (lines.isEmpty()) return;
        CampaignFleetAPI armada = decoded ? HefBattleReinforcements.findArmada() : null;
        HefIntercepts intercepts = new HefIntercepts(engine, lines,
                armada == null ? null : armada.getFlagship(), battle, decoded);
        engine.getCustomData().put(ENGINE_KEY, intercepts);
        engine.addPlugin(intercepts);
    }

    private static HefIntercepts in(CombatEngineAPI engine) {
        if (engine == null || engine.getCustomData() == null) return null;
        Object found = engine.getCustomData().get(ENGINE_KEY);
        return found instanceof HefIntercepts ? (HefIntercepts) found : null;
    }

    /** Combat-only reinforcements have no campaign battle source fleet. */
    static void landed(CombatEngineAPI engine, FleetMemberAPI member) {
        HefIntercepts intercepts = in(engine);
        if (intercepts != null) intercepts.peregrini.landed(member);
    }

    /** An event spoken by this ship, or by any HEF ship when speaker is null. */
    static void report(CombatEngineAPI engine, String event, String speaker) {
        HefIntercepts intercepts = in(engine);
        if (intercepts != null) intercepts.say(event, speaker);
    }

    /** A strike group event, spoken by its squadron. */
    static void reportStrike(CombatEngineAPI engine, String event) {
        HefIntercepts intercepts = in(engine);
        if (intercepts != null) intercepts.say(event, intercepts.squadron + " Squadron");
    }

    /** Who is coming, as the two names the lines use: "Avi" and "Peregrinus". */
    static void reportIncoming(CombatEngineAPI engine, String commander, String force) {
        HefIntercepts intercepts = in(engine);
        if (intercepts != null) {
            intercepts.say(REINFORCEMENTS, null, "{commander}", commander, "{force}", force);
        }
    }

    /** The ships that jumped in; the HEF hears about it when the last of them is gone. */
    static void watchJumpIn(CombatEngineAPI engine, List<ShipAPI> ships) {
        HefIntercepts intercepts = in(engine);
        if (intercepts != null && !ships.isEmpty()) intercepts.jumpedIn = ships;
    }

    // ----- The battle ----------------------------------------------------------------------

    @Override
    public void advance(float amount, List<InputEventAPI> events) {
        if (engine.isPaused()) return;
        elapsed += amount;
        if (elapsed < nextCheck) return;
        nextCheck = elapsed + CHECK_INTERVAL;
        if (engine.isCombatOver()) {
            engine.removePlugin(this);
            return;
        }
        CombatFleetManagerAPI enemy = engine.getFleetManager(FleetSide.ENEMY);
        peregrini.check(enemy);
        if (!hearHef) return;
        FleetMemberAPI lastLost = null;
        for (FleetMemberAPI member : enemy.getDisabledCopy()) if (noteLost(member)) lastLost = member;
        for (FleetMemberAPI member : enemy.getDestroyedCopy()) if (noteLost(member)) lastLost = member;
        if (lastLost != null && elapsed >= nextDestroyed) {
            nextDestroyed = elapsed + DESTROYED_GAP;
            say(DESTROYED, nameOf(lastLost));
        }
        if (jumpedIn != null && allGone(jumpedIn)) {
            jumpedIn = null;
            say(REINFORCEMENT_FAILURE, null);
        }
        if (elapsed >= nextAmbient && chatter.isQuiet(AMBIENT_QUIET)) {
            nextAmbient = elapsed + AMBIENT_MIN + chatter.random.nextFloat() * (AMBIENT_MAX - AMBIENT_MIN);
            say(HefChatter.isEnemyLosing(engine) ? DESPERATION : COMBAT, null);
        }
    }

    private boolean noteLost(FleetMemberAPI member) {
        return lost.add(member) && canSpeak(member);
    }

    private boolean allGone(List<ShipAPI> ships) {
        for (ShipAPI ship : ships) {
            if (ship.isAlive() && engine.isEntityInPlay(ship)) return false;
        }
        return true;
    }

    /** The relay cipher covers both HEF and Peregrinus channels. Voss speaks separately. */
    private boolean canSpeak(FleetMemberAPI member) {
        return !member.isFighterWing() && member != vossFlagship && !CountryHome.isCountryHome(member);
    }

    private static String nameOf(FleetMemberAPI member) {
        String name = member == null ? null : member.getShipName();
        return name == null || name.isEmpty() ? DEFAULT_SPEAKER : name;
    }

    private String squadronName() {
        String name = chatter.pick(SQUADRONS);
        return name == null ? DEFAULT_SPEAKER : name;
    }

    void say(String event, String speaker, String... tokens) {
        if (!hearHef) return;
        String text = chatter.pick(event);
        if (text == null) return;
        if (speaker == null) {
            List<FleetMemberAPI> ships = new ArrayList<FleetMemberAPI>();
            for (FleetMemberAPI member : engine.getFleetManager(FleetSide.ENEMY).getDeployedCopy()) {
                if (canSpeak(member)) ships.add(member);
            }
            if (ships.isEmpty()) return;
            speaker = nameOf(ships.get(chatter.random.nextInt(ships.size())));
        }
        text = text.replace("{squadron_name}", squadron);
        if (text.contains("{random_squadron}")) text = text.replace("{random_squadron}", squadronName());
        chatter.print(speaker, text, tokens);
    }
}
