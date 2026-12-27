package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.impl.combat.BattleCreationPluginImpl;

/** Preserve the dense asteroid field around Cambra. */
public final class HefArmadaBattleCreationPlugin extends BattleCreationPluginImpl {
    private final boolean cambra;

    public HefArmadaBattleCreationPlugin() { this(false); }

    HefArmadaBattleCreationPlugin(boolean cambra) {
        this.cambra = cambra;
    }

    @Override
    protected float countNearbyAsteroids(CampaignFleetAPI playerFleet) {
        float nearby = super.countNearbyAsteroids(playerFleet);
        // Vanilla places 20 * (nearby + 1) rocks. Keep at least 240 even on an inside approach.
        return cambra ? Math.max(11f, nearby) : nearby;
    }
}
