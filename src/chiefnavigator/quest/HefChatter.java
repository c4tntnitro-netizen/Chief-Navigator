package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.rules.RuleAPI;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Combat chatter for one battle, shared by HefIntercepts, PeregriniChatter and VossChatter:
 * picking a line, filling its {tokens} and putting it in the combat message log, top left.
 * Also the slow check of whether the enemy side is losing.
 */
final class HefChatter {
    /** The enemy is losing at this share of its deployment points lost... */
    static final float LOSING_SHARE = 0.35f;
    /** ...if that is also this many times the player side's share. */
    static final float LOSING_RATIO = 1.5f;
    static final float LOSING_CHECK_INTERVAL = 4f;

    static final String RULE_PREFIX = "chiefNavigatorChatter_";
    private static final String LAST_LINE = "chief_navigator_hef_chatter_last_line";
    private static final String LOSING = "chief_navigator_hef_chatter_losing";

    private final CombatEngineAPI engine;
    private final Map<String, List<String>> lines;
    private final Map<String, String> lastSaid = new HashMap<String, String>();
    final Random random = new Random();

    HefChatter(CombatEngineAPI engine, Map<String, List<String>> lines) {
        this.engine = engine;
        this.lines = lines;
    }

    /** Read the already loaded, unconditional rules once per battle. Keep the native OR
     * alternatives in source order so Palatine's loss can play the whole exchange. */
    static Map<String, List<String>> load(String trigger) {
        Map<String, List<String>> result = new HashMap<String, List<String>>();
        for (RuleAPI rule : Global.getSector().getRules().getAllMatching(
                null, trigger, null, Collections.emptyMap())) {
            if (!rule.getId().startsWith(RULE_PREFIX)) continue;
            List<String> lines = rule.getText().stream().filter(line -> !line.isBlank()).toList();
            if (!lines.isEmpty()) result.put(rule.getId().substring(RULE_PREFIX.length()), lines);
        }
        return result;
    }

    /** Every line of an event in order, for a scripted exchange. */
    List<String> all(String event) {
        List<String> found = lines.get(event);
        return found == null ? Collections.<String>emptyList() : found;
    }

    /** A random line, never the same one twice running while there are others; null if none. */
    String pick(String event) {
        List<String> choices = all(event);
        if (choices.isEmpty()) return null;
        int index = random.nextInt(choices.size());
        if (choices.size() > 1 && choices.get(index).equals(lastSaid.get(event))) {
            index = (index + 1) % choices.size();
        }
        lastSaid.put(event, choices.get(index));
        return choices.get(index);
    }

    /** tokens: name, value, name, value... */
    void print(String speaker, String text, String... tokens) {
        if (text == null || engine.getCombatUI() == null) return;
        for (int i = 0; i + 1 < tokens.length; i += 2) text = text.replace(tokens[i], tokens[i + 1]);
        markSpeaking();
        engine.getCombatUI().addMessage(0, Misc.getNegativeHighlightColor(), speaker,
                Misc.getTextColor(), ": " + text);
    }

    private void markSpeaking() {
        engine.getCustomData().put(LAST_LINE, engine.getTotalElapsedTime(false));
    }

    /** No line from any speaker for this many seconds. */
    boolean isQuiet(float seconds) {
        Object last = engine.getCustomData().get(LAST_LINE);
        return !(last instanceof Float) || engine.getTotalElapsedTime(false) - (Float) last >= seconds;
    }

    // ----- Winning or losing ---------------------------------------------------------------

    static boolean isEnemyLosing(CombatEngineAPI engine) {
        return isEnemyLosing(engine, LOSING_CHECK_INTERVAL);
    }

    /** Share the last casualty count with an armed transverse jump. */
    static boolean isEnemyLosing(CombatEngineAPI engine, float maxAge) {
        float now = engine.getTotalElapsedTime(false);
        Object cached = engine.getCustomData().get(LOSING);
        if (cached instanceof float[] && now - ((float[]) cached)[0] < maxAge) {
            return ((float[]) cached)[1] > 0f;
        }
        float enemy = lostShare(engine.getFleetManager(FleetSide.ENEMY));
        float player = lostShare(engine.getFleetManager(FleetSide.PLAYER));
        boolean losing = enemy >= LOSING_SHARE && enemy >= player * LOSING_RATIO;
        engine.getCustomData().put(LOSING, new float[] {now, losing ? 1f : 0f});
        return losing;
    }

    /** Deployment points destroyed or disabled, as a share of everything the side brought. */
    static float lostShare(CombatFleetManagerAPI side) {
        if (side == null) return 0f;
        Set<FleetMemberAPI> seen = Collections.newSetFromMap(new IdentityHashMap<FleetMemberAPI, Boolean>());
        float lost = points(side.getDestroyedCopy(), seen) + points(side.getDisabledCopy(), seen);
        float left = points(side.getDeployedCopy(), seen) + points(side.getReservesCopy(), seen);
        return lost + left <= 0f ? 0f : lost / (lost + left);
    }

    private static float points(List<FleetMemberAPI> members, Set<FleetMemberAPI> seen) {
        float total = 0f;
        for (FleetMemberAPI member : members) {
            if (!member.isFighterWing() && seen.add(member)) total += member.getDeploymentPointsCost();
        }
        return total;
    }
}
