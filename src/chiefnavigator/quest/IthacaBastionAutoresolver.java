package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.BattleAutoresolverPluginImpl;
import java.util.List;

/**
 * Vanilla's autoresolver with one change: Ithaca's wall bastions never lose. The side
 * holding a bastion always wins (vanilla caps the winner's advantage at 10x, so the
 * attackers take heavy losses), and bastion ships take no damage. Everything else,
 * including allied ships on the bastion's side, resolves exactly as in vanilla.
 * Supplied through {@link TreadmillCampaignPlugin#pickBattleAutoresolverPlugin}.
 */
public final class IthacaBastionAutoresolver extends BattleAutoresolverPluginImpl {
    private static final String BASTION_HULL_PREFIX = "chief_navigator_ithaca_intact_base";

    public IthacaBastionAutoresolver(BattleAPI battle) {
        super(battle);
    }

    static boolean isBastionMember(FleetMemberAPI member) {
        if (member == null || member.getHullSpec() == null) return false;
        String hull = member.getHullSpec().getBaseHullId();
        if (hull == null) hull = member.getHullSpec().getHullId();
        return hull != null && hull.startsWith(BASTION_HULL_PREFIX);
    }

    static boolean containsBastion(CampaignFleetAPI fleet) {
        if (fleet == null || fleet.getFleetData() == null) return false;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (isBastionMember(member)) return true;
        }
        return false;
    }

    /** True when either side of the battle includes an Ithaca bastion. */
    public static boolean involvesBastion(BattleAPI battle) {
        if (battle == null) return false;
        List<CampaignFleetAPI> fleets = battle.getBothSides();
        if (fleets == null) return false;
        for (CampaignFleetAPI fleet : fleets) {
            if (containsBastion(fleet)) return true;
        }
        return false;
    }

    @Override
    protected FleetAutoresolveData computeDataForFleet(CampaignFleetAPI fleet) {
        FleetAutoresolveData data = super.computeDataForFleet(fleet);
        if (data != null && containsBastion(fleet)) {
            data.fightingStrength = Math.max(data.fightingStrength, 1f) * 1000f;
        }
        return data;
    }

    @Override
    protected FleetMemberBattleOutcome computeOutcomeForFleetMember(
            FleetMemberAutoresolveData data, float advantageInBattle,
            float maxDamage, boolean escaping, boolean enemyEscaping) {
        if (data != null && isBastionMember(data.member)) {
            // Vanilla's UNSCATHED branch: clear the damage report and apply no damage.
            data.member.getStatus().resetDamageTaken();
            return FleetMemberBattleOutcome.UNSCATHED;
        }
        return super.computeOutcomeForFleetMember(
                data, advantageInBattle, maxDamage, escaping, enemyEscaping);
    }
}
