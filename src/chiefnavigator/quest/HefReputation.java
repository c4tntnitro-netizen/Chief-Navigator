package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.RepLevel;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.RelationshipAPI;
import com.fs.starfarer.api.impl.campaign.CoreReputationPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import java.awt.Color;

/** Only the expedition and its hidden Peregrinus faction use this policy. */
final class HefReputation extends CoreReputationPlugin {
    static final String CEILING = "$chief_navigator_hef_rep_ceiling_v1";

    /** Also catch direct faction edits that bypass reputation actions. Save the lowest
     * standing reached, including losses short of Hostile and losses after the stand-down. */
    static void enforce(FactionAPI hef, FactionAPI tfp) {
        if (hef == null) return;
        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        Object previous = memory.get(CEILING);
        float current = hef.getRelationship(Factions.PLAYER);
        float peregrinus = tfp == null ? current : tfp.getRelationship(Factions.PLAYER);
        float ceiling = previous instanceof Number n ? n.floatValue() : 0f;
        float standing = Math.min(ceiling, Math.min(current, peregrinus));
        if (current > standing) hef.setRelationship(Factions.PLAYER, standing);
        if (tfp != null && peregrinus > standing) tfp.setRelationship(Factions.PLAYER, standing);
        if (previous == null || standing < ceiling) memory.set(CEILING, standing);
    }

    /** A forced defense against a crew or an inspection patrol is their attack. */
    static boolean playerAttacksExpedition(com.fs.starfarer.api.campaign.BattleAPI battle) {
        if (battle == null || battle.getNonPlayerSide() == null) return false;
        for (var fleet : battle.getNonPlayerSide()) {
            if (fleet == null || !HegemonyExpeditionFaction.isExpeditionFaction(fleet.getFaction())) continue;
            MemoryAPI memory = fleet.getMemoryWithoutUpdate();
            if (memory != null && (memory.getBoolean(HefRequisitionCrews.TURNED)
                    || memory.getBoolean(PeregriniInspections.REFUSED))) continue;
            return true;
        }
        return false;
    }

    @Override
    public ReputationAdjustmentResult handlePlayerReputationAction(Object action, String factionId) {
        FactionAPI faction = Global.getSector().getFaction(factionId);
        if (faction == null) return new ReputationAdjustmentResult(0f);
        // Auto-resolved pursuits and raids may have no combat frame or station delegate.
        Object combatAction = action instanceof RepActionEnvelope e ? e.action : action;
        if (combatAction == RepActions.COMBAT_NORMAL || combatAction == RepActions.COMBAT_NORMAL_TOFF
                || combatAction == RepActions.COMBAT_AGGRESSIVE || combatAction == RepActions.COMBAT_AGGRESSIVE_TOFF) {
            var player = Global.getSector().getPlayerFleet();
            var battle = player == null ? null : player.getBattle();
            if (battle == null || battle.getNonPlayerSide() == null || battle.getNonPlayerSide().isEmpty()
                    || playerAttacksExpedition(battle)) {
                float before = faction.getRelationship(Factions.PLAYER);
                HegemonyExpeditionQuest.commitAttack(action instanceof RepActionEnvelope e && e.withMessage
                        ? e.textPanel : null);
                float delta = faction.getRelationship(Factions.PLAYER) - before;
                if (delta != 0f) Global.getSector().reportPlayerReputationChange(HegemonyExpeditionFaction.ID, delta);
                return new ReputationAdjustmentResult(delta);
            }
        }
        // Let vanilla calculate limits, penalties, and messages. A blocked reward should be
        // silent, even if the original action normally prints a "no change" notification.
        if (action instanceof RepActionEnvelope e) {
            action = new RepActionEnvelope(e.action, e.param, e.message, e.textPanel, false, e.withMessage, e.reason);
        } else if (action instanceof RepActions type) {
            action = new RepActionEnvelope(type, null, null, false);
        }
        return handlePlayerReputationActionInner(action, factionId, null, new LossesOnly(faction.getRelToPlayer()));
    }

    /** CoreReputationPlugin can raise standing through a minimum level or a positive delta. */
    private record LossesOnly(RelationshipAPI actual) implements RelationshipAPI {
        public boolean adjustRelationship(float delta, RepLevel limit) {
            return delta < 0f && actual.adjustRelationship(delta, limit);
        }
        public boolean ensureAtWorst(RepLevel level) { return false; }
        public boolean ensureAtBest(RepLevel level) { return actual.ensureAtBest(level); }
        public void setRel(float value) { if (value < getRel()) actual.setRel(value); }
        public void setLevel(RepLevel level) { if (!isAtBest(level)) actual.setLevel(level); }
        public float getRel() { return actual.getRel(); }
        public RepLevel getLevel() { return actual.getLevel(); }
        public boolean isAtWorst(RepLevel level) { return actual.isAtWorst(level); }
        public boolean isAtBest(RepLevel level) { return actual.isAtBest(level); }
        public boolean isHostile() { return actual.isHostile(); }
        public int getRepInt() { return actual.getRepInt(); }
        public Color getRelColor() { return actual.getRelColor(); }
        public Color getRelColor(RepLevel level) { return actual.getRelColor(level); }
        public RelationshipTarget getTarget() { return actual.getTarget(); }
        public void setTarget(RelationshipTarget target) { actual.setTarget(target); }
    }
}
