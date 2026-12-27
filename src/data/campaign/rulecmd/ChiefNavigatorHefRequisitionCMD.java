package data.campaign.rulecmd;

import chiefnavigator.quest.HefRequisitionCrews;
import chiefnavigator.quest.HegemonyExpeditionInteraction;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.util.Misc.Token;
import java.util.List;
import java.util.Map;

/**
 * HEF salvage crews' supply requisitions (HefRequisitionCrews). Prose and choices live in
 * rules.csv; the target is the crew the player is in an encounter with.
 *
 *   canAsk   - query: this crew may hail now (only while the HEF is not Hostile). The crews
 *              of Avici and Anatolia have their own command, ChiefNavigatorHefHailCMD.
 *   prepare  - stores the amount asked in $entity.chief_navigator_hef_requisition_amount
 *   canPay   - query: the player carries that many supplies
 *   pay      - hands them over; the crew's quota is met and it stops asking
 */
public final class ChiefNavigatorHefRequisitionCMD extends BaseCommandPlugin {
    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
                           Map<String, MemoryAPI> memoryMap) {
        if (dialog == null || params.isEmpty() || Global.getSector() == null) return false;
        if (!(dialog.getInteractionTarget() instanceof CampaignFleetAPI)) return false;
        CampaignFleetAPI crew = (CampaignFleetAPI) dialog.getInteractionTarget();
        String action = params.get(0).getString(memoryMap);
        if ("canAsk".equals(action)) return HefRequisitionCrews.canAsk(crew);

        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null || player.getCargo() == null) return false;
        MemoryAPI memory = crew.getMemoryWithoutUpdate();
        float supplies = player.getCargo().getSupplies();
        if ("prepare".equals(action)) {
            memory.set(HefRequisitionCrews.AMOUNT, "" + HefRequisitionCrews.amountFor(supplies), 0f);
            return true;
        }
        int amount = amount(memory, supplies);
        if ("canPay".equals(action)) return supplies >= amount;
        if ("pay".equals(action)) {
            if (memory.getBoolean(HefRequisitionCrews.PAID) || supplies < amount) return false;
            player.getCargo().removeSupplies(amount);
            AddRemoveCommodity.addCommodityLossText(Commodities.SUPPLIES, amount, dialog.getTextPanel());
            HefRequisitionCrews.markPaid(crew);
            HegemonyExpeditionInteraction.noteExtortion(crew);
            return true;
        }
        return false;
    }

    /** The amount stated when the crew hailed; recomputed if that note has expired. */
    private static int amount(MemoryAPI memory, float supplies) {
        Object stored = memory.get(HefRequisitionCrews.AMOUNT);
        if (stored != null) {
            try {
                return Integer.parseInt(stored.toString());
            } catch (NumberFormatException ignored) {
                // Fall through to a fresh figure.
            }
        }
        return HefRequisitionCrews.amountFor(supplies);
    }
}
