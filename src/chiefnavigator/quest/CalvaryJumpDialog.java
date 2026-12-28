package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI.JumpDestination;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.JumpPointInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.Random;

/** Extends the ordinary system exit dialog, including vanilla's one-click option. */
final class CalvaryJumpDialog extends JumpPointInteractionDialogPluginImpl {
    private InteractionDialogAPI dialog;
    private JumpPointAPI source;

    @Override public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        source = (JumpPointAPI) dialog.getInteractionTarget();
        super.init(dialog);
    }

    @Override public void optionSelected(String text, Object option) {
        var sector = Global.getSector();
        var fleet = sector.getPlayerFleet();
        var exit = outbound(option);
        if (exit == null || fleet.isInHyperspaceTransition() || !CalvaryChildren.effectsActive()) {
            super.optionSelected(text, option);
            return;
        }
        var ui = sector.getCampaignUI();
        var arrival = shortcut(source, ui.getCurrentCourseTarget(), ui.getUltimateCourseTarget(), Misc.random);
        float before = fleet.getCargo().getFuel();
        if (arrival == null) {
            super.optionSelected(text, option);
        } else {
            // Keep the original departure costs. Only this transit gets a different destination.
            dialog.dismiss();
            sector.setPaused(false);
            computeAndApplyJumpPay(source.getContainingLocation(), exit.getContainingLocation());
            sector.doHyperspaceTransition(fleet, source, new JumpDestination(arrival, null));
            fleet.getCargo().removeFuel(fuelCost);
        }
        if (fleet.isInHyperspaceTransition()) {
            float paid = Math.min(fuelCost, before - fleet.getCargo().getFuel());
            CalvaryChildren.fuel(fleet, CalvaryChildren.JUMP, paid, Misc.random);
        }
    }

    private SectorEntityToken outbound(Object option) {
        // Vanilla maps its private JUMP_1 ... JUMP_9 enum to the destination list in order.
        if (!canAfford || !(option instanceof Enum<?> id) || !id.name().startsWith("JUMP_")
                || source.getMemoryWithoutUpdate().getBoolean(UNSTABLE_KEY)) return null;
        int index = 1;
        for (var link : source.getDestinations()) {
            if (id.name().equals("JUMP_" + index++)) {
                var exit = link.getDestination();
                return exit != null && exit.isInHyperspace() ? exit : null;
            }
        }
        return null;
    }

    static JumpPointAPI shortcut(JumpPointAPI source, SectorEntityToken step,
            SectorEntityToken target, Random rng) {
        if (target == null || target.isExpired() || target == source
                || !(source.getContainingLocation() instanceof StarSystemAPI origin)
                || (step != null && step != source && step.getContainingLocation() == origin)) return null;
        StarSystemAPI destination;
        if (target.getContainingLocation() instanceof StarSystemAPI system) destination = system;
        else if (Misc.isHyperspaceAnchor(target)) destination = Misc.getStarSystemForAnchor(target);
        else if (target instanceof JumpPointAPI jump) destination = jump.getDestinationStarSystem();
        else return null;
        if (destination == null || destination == origin || destination.hasTag(Tags.SYSTEM_CUT_OFF_FROM_HYPER)) return null;
        if (!CalvaryChildren.rainbow() && rng.nextInt(100) != 0) return null;

        var choices = new ArrayList<JumpPointAPI>();
        for (var token : destination.getJumpPoints()) {
            if (!(token instanceof JumpPointAPI point) || point.isExpired() || point.isWormhole()
                    || point.getContainingLocation() != destination || point.hasTag(Tags.NON_CLICKABLE)
                    || point.getMemoryWithoutUpdate().getBoolean(UNSTABLE_KEY)) continue;
            for (var link : point.getDestinations()) {
                var other = link.getDestination();
                if (other != null && !other.isExpired() && other.isInHyperspace()) {
                    choices.add(point);
                    break;
                }
            }
        }
        return choices.isEmpty() ? null : choices.get(rng.nextInt(choices.size()));
    }
}
