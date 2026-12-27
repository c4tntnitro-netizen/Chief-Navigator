package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.CombatTaskManagerAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.mission.FleetSide;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * Admiral Voss's own traffic in battles against his armada, heard like the rest of the HEF's
 * once Sinni has broken the encryption (HefIntercepts.canHear): his arrival, orders while
 * he holds his own and others once he is losing (HefChatter.isEnemyLosing), Battlestation
 * Palatine (the forward base above Old Milix), Country Home, and his withdrawal. Lines live
 * in rules.csv under ChiefNavigatorVossChatter.
 *
 * Added on a battle's first frame (PeregriniTransverseJump.decide). Looks at the battle
 * every two seconds and only compares fleet lists. Falls silent when his flagship is lost.
 */
public final class VossChatter extends BaseEveryFrameCombatPlugin {
    static final String TRIGGER = "ChiefNavigatorVossChatter";
    static final String EPITHET = "voss_epithet";
    static final String INTRO = "voss_intro";
    static final String COMBAT = "voss_combat";
    static final String DESPERATION = "voss_desperation";
    static final String PALATINE = "voss_palatine";
    static final String PALATINE_LOST = "voss_palatine_lost";
    static final String COUNTRY_HOME = "voss_country_home";
    static final String COUNTRY_HOME_LOST = "voss_country_home_defeated";
    static final String RETREAT = "voss_retreat";
    static final String SPEAKER = "Admiral Voss";

    private static final String ENGINE_KEY = "chief_navigator_voss_chatter";
    private static final float CHECK_INTERVAL = 2f;
    private static final float INTRO_DELAY = 4f;
    /** Seconds between two of his lines said back to back. */
    private static final float LINE_GAP = 3f;
    private static final float AMBIENT_MIN = 25f;
    private static final float AMBIENT_MAX = 45f;
    private static final float AMBIENT_QUIET = 6f;

    /** He introduces himself once per battle, not again when the player re-engages. */
    private static WeakReference<BattleAPI> introduced = new WeakReference<BattleAPI>(null);

    private final CombatEngineAPI engine;
    private final HefChatter chatter;
    private final FleetMemberAPI flagship;
    private final String epithet;
    private final boolean introduce;
    /** The forward base's own defenders are in this battle. */
    private final boolean palatine;
    private final Deque<String> queue = new ArrayDeque<>();
    private float elapsed = 0f;
    private float nextCheck = INTRO_DELAY;
    private float nextLine = 0f;
    private float nextAmbient = 0f;
    private boolean opened = false;
    private boolean countryHomeSeen = false;
    private boolean countryHomeLost = false;
    private boolean palatineLost = false;
    private boolean withdrawing = false;

    VossChatter(CombatEngineAPI engine, Map<String, List<String>> lines, FleetMemberAPI flagship,
            boolean introduce, boolean palatine) {
        this.engine = engine;
        this.chatter = new HefChatter(engine, lines);
        this.flagship = flagship;
        this.introduce = introduce;
        this.palatine = palatine;
        String name = chatter.pick(EPITHET);
        this.epithet = name == null ? "" : name;
    }

    static void addIfNeeded(CombatEngineAPI engine, BattleAPI battle, CampaignFleetAPI player) {
        if (!HefIntercepts.canHear(player)
                || Global.getSector().getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionQuest.DONE)) return;
        CampaignFleetAPI armada = HefBattleReinforcements.findArmada();
        if (armada == null || battle == null || armada.getBattle() != battle || battle.getNonPlayerSide() == null
                || !battle.getNonPlayerSide().contains(armada) || armada.getFlagship() == null
                || engine.getCustomData().containsKey(ENGINE_KEY)) return;
        Map<String, List<String>> lines = HefChatter.load(TRIGGER);
        if (lines.isEmpty()) return;
        VossChatter voss = new VossChatter(engine, lines, armada.getFlagship(), introduced.get() != battle,
                isPalatineBattle(battle));
        introduced = new WeakReference<BattleAPI>(battle);
        engine.getCustomData().put(ENGINE_KEY, voss);
        engine.addPlugin(voss);
    }

    private static boolean isPalatineBattle(BattleAPI battle) {
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        SectorEntityToken base = alpha == null ? null : OdysseyExpanseSystem.findHegemonyFobBattlestation(alpha);
        return base != null && HefBattleReinforcements.defendersInBattle(
                base, HegemonyBaseInteraction.DEFENDERS, battle);
    }

    @Override
    public void advance(float amount, List<InputEventAPI> events) {
        if (engine.isPaused()) return;
        elapsed += amount;
        if (!queue.isEmpty() && elapsed >= nextLine) {
            nextLine = elapsed + LINE_GAP;
            chatter.print(SPEAKER, queue.poll(), "{voss_epithet}", epithet);
        }
        if (elapsed < nextCheck) return;
        nextCheck = elapsed + CHECK_INTERVAL;
        if (engine.isCombatOver() || withdrawing && queue.isEmpty()) {
            engine.removePlugin(this);
            return;
        }
        if (!withdrawing) observe(engine.getFleetManager(FleetSide.ENEMY));
    }

    private void observe(CombatFleetManagerAPI enemy) {
        List<FleetMemberAPI> lost = new ArrayList<FleetMemberAPI>(enemy.getDisabledCopy());
        lost.addAll(enemy.getDestroyedCopy());
        if (lost.contains(flagship) || enemy.getRetreatedCopy().contains(flagship)) {
            engine.removePlugin(this);
            return;
        }
        if (!opened) {
            opened = true;
            nextAmbient = elapsed + AMBIENT_MIN;
            if (introduce) add(INTRO);
            if (palatine) add(PALATINE);
        }
        if (palatine && !palatineLost && hasStation(lost)) {
            palatineLost = true;
            queue.clear();
            queue.addAll(chatter.all(PALATINE_LOST));
        }
        if (!countryHomeSeen && hasCountryHome(enemy.getDeployedCopy())) {
            countryHomeSeen = true;
            add(COUNTRY_HOME);
        }
        if (!countryHomeLost && hasCountryHome(lost)) {
            countryHomeSeen = true;
            countryHomeLost = true;
            add(COUNTRY_HOME_LOST);
        }
        CombatTaskManagerAPI tasks = enemy.getTaskManager(false);
        if (tasks != null && tasks.isInFullRetreat()) {
            withdrawing = true;
            queue.clear();
            add(RETREAT);
            return;
        }
        if (queue.isEmpty() && elapsed >= nextAmbient && chatter.isQuiet(AMBIENT_QUIET)) {
            nextAmbient = elapsed + AMBIENT_MIN + chatter.random.nextFloat() * (AMBIENT_MAX - AMBIENT_MIN);
            add(HefChatter.isEnemyLosing(engine) ? DESPERATION : COMBAT);
        }
    }

    private void add(String event) {
        String line = chatter.pick(event);
        if (line != null) queue.add(line);
    }

    private static boolean hasStation(List<FleetMemberAPI> members) {
        for (FleetMemberAPI member : members) if (member.isStation()) return true;
        return false;
    }

    private static boolean hasCountryHome(List<FleetMemberAPI> members) {
        for (FleetMemberAPI member : members) if (CountryHome.isCountryHome(member)) return true;
        return false;
    }
}
