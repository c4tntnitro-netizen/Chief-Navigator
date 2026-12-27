package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.EngagementResultForFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.BattleCreationContext;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.fleet.FleetGoal;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.BattleAutoresolverPluginImpl;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireBest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Vanilla's fleet dialog for a Task Force Peregrinus Q-ship convoy (HefQShipRouteManager).
 *
 * Delegating pursuit uses the vanilla picker and autoresolver. The Q-ships hit the
 * selected pursuers before vanilla processes casualties. In manual combat the
 * convoy turns to fight and deploys its decoys for QShipReveal.
 */
public final class QShipInteractionDialog extends FleetInteractionDialogPluginImpl {
    static final String SECOND_IN_COMMAND_TRIGGER = "ChiefNavigatorQShipSecondInCommand";

    public QShipInteractionDialog() {
        super(createConfig());
    }

    static FIDConfig createConfig() {
        FIDConfig config = new FIDConfig();
        config.delegate = new BaseFIDDelegate() {
            @Override
            public void battleContextCreated(InteractionDialogAPI dialog, BattleCreationContext bcc) {
                bcc.enemyDeployAll = true;
            }
        };
        return config;
    }

    /** The convoy's goal once the battle starts: a fleeing convoy turns and fights. */
    static FleetGoal convoyGoal(FleetGoal goal) {
        return goal == FleetGoal.ESCAPE ? FleetGoal.ATTACK : goal;
    }

    @Override
    public void optionSelected(String text, Object optionData) {
        if (optionData == OptionId.CONTINUE_INTO_BATTLE) otherGoal = convoyGoal(otherGoal);
        super.optionSelected(text, optionData);
    }

    @Override
    protected String getString(String id) {
        String value = super.getString(id);
        // Keep the order description, omit vanilla's assurance of a risk-free pursuit.
        if ("tooltipPursueAutoresolve".equals(id) && value.contains(". ")) {
            return value.substring(0, value.indexOf(". ") + 1);
        }
        return value;
    }

    @Override
    public void backFromEngagement(EngagementResultAPI result) {
        if (result instanceof BattleAutoresolverPluginImpl.EngagementResultImpl
                && result.getLoserResult().getGoal() == FleetGoal.ESCAPE
                && result.didPlayerWin() && hasDecoy(result.getLoserResult())
                && ambushPursuers(result.getWinnerResult())) {
            Map<String, MemoryAPI> memoryMap = getMemoryMap();
            if (memoryMap != null) FireBest.fire(null, dialog, memoryMap, SECOND_IN_COMMAND_TRIGGER);
        }
        super.backFromEngagement(result);
    }

    static boolean hasDecoy(EngagementResultForFleetAPI convoy) {
        // Vanilla sorts all fleeing ships into these lists before returning the result.
        for (FleetMemberAPI ship : convoy.getRetreated()) {
            if (HefQShipRouteManager.warshipFor(ship.getVariant()) != null) return true;
        }
        for (FleetMemberAPI ship : convoy.getDisabled()) {
            if (HefQShipRouteManager.warshipFor(ship.getVariant()) != null) return true;
        }
        return false;
    }

    static boolean ambushPursuers(EngagementResultForFleetAPI pursuit) {
        // Vanilla includes allied ships alongside the player's picks.
        List<FleetMemberAPI> ships = new ArrayList<>(pursuit.getDeployed());
        ships.removeIf(ship -> ship.isAlly() || ship.isFighterWing() || ship.isMothballed());
        if (ships.isEmpty()) return false;
        Collections.shuffle(ships);
        int disabled = (ships.size() + 1) / 2;
        for (int i = 0; i < ships.size(); i++) {
            FleetMemberAPI ship = ships.get(i);
            if (i < disabled) ship.getStatus().disable();
            else ship.getStatus().applyHullFractionDamage(0.35f);
            if (ship.getStatus().getHullFraction() <= 0f) {
                pursuit.getDeployed().remove(ship);
                pursuit.getDisabled().add(ship);
            }
        }
        return true;
    }
}
