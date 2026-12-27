package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCampaignEntityPickerListener;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.impl.campaign.RuleBasedInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.misc.GateHaulerIntel;
import com.fs.starfarer.api.loading.Description;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.Map;

/** Dispatch from the yard or visit an individual Hauler to give it orders. */
public final class GateHaulerDepotDialog extends ChoicePreservingDialogPlugin {
    private InteractionDialogAPI dialog;

    @Override
    protected void initConversation(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        var depot = dialog.getInteractionTarget();
        dialog.getVisualPanel().showImageVisual(depot.getCustomInteractionDialogImageVisual());
        var text = dialog.getTextPanel();
        var desc = Global.getSettings().getDescription(depot.getCustomDescriptionId(), Description.Type.CUSTOM);
        for (var paragraph : desc.getText1().split("\\R\\s*\\R")) text.addPara(paragraph);
        var options = dialog.getOptionPanel();
        int available = 0;
        for (int n = 1; n <= GateHaulerDepot.BERTHS; n++) {
            var ship = docked(depot, GateHaulerDepot.shipId(n));
            if (ship == null) continue;
            ship.setDiscoverable(false);
            options.addOption("Dispatch " + ship.getName(), ship.getId());
            available++;
        }
        if (available == 0) text.addPara("All five berths are empty.");
        else text.addPara("Select a Persean Sector destination for each Hauler. Meet it there to deploy its Gate at a free stable location.");
        options.addOption("Leave", "leave");
        options.setShortcut("leave", Keyboard.KEY_ESCAPE, false, false, false, false);
    }

    static SectorEntityToken docked(SectorEntityToken depot, String id) {
        var ship = depot.getContainingLocation().getEntityById(id);
        return GateHaulerDepot.isHauler(ship) && ship.getOrbitFocus() == depot && idle(ship) ? ship : null;
    }

    private static boolean idle(SectorEntityToken ship) {
        var flags = ship.getMemoryWithoutUpdate();
        return ship.isAlive() && flags.getBoolean("$activated")
                && !flags.getBoolean("$inTransit") && !flags.getBoolean("$deploying")
                && !ship.hasTag(Tags.NON_CLICKABLE);
    }

    @Override
    protected void handleOptionSelected(String text, Object data) {
        if ("leave".equals(data)) { dialog.dismiss(); return; }
        if (data instanceof String id) {
            var ship = docked(dialog.getInteractionTarget(), id);
            if (ship != null) selectDestination(dialog, ship);
        }
    }

    /** Preserve the native per-entity lifecycle, with a distinct title for each dispatch. */
    public static final class HaulerIntel extends GateHaulerIntel {
        public HaulerIntel(SectorEntityToken ship) { super(ship); }
        @Override public String getName() { return getGateHauler().getName(); }
    }

    static GateHaulerIntel track(SectorEntityToken ship) {
        var intel = GateHaulerIntel.get(ship);
        if (intel == null) {
            intel = new HaulerIntel(ship);
            Global.getSector().getIntelManager().addIntel(intel, true);
        }
        return intel;
    }

    /** Retain the vanilla open, in-transit and irreversible deployment interactions. */
    static final class HaulerOrders extends RuleBasedInteractionDialogPluginImpl {
        private InteractionDialogAPI dialog;

        @Override public void init(InteractionDialogAPI dialog) {
            this.dialog = dialog;
            var ship = dialog.getInteractionTarget();
            ship.setDiscoverable(false);
            track(ship);
            super.init(dialog);
        }

        @Override public void optionSelected(String text, Object data) {
            var ship = dialog.getInteractionTarget();
            if ("gh_selectDestination".equals(data)) {
                if (idle(ship)) selectDestination(dialog, ship);
                return;
            }
            if ("gh_deployConfirm".equals(data)) {
                // Vanilla chooses the nearest stable point, even if another Hauler has just claimed it.
                var nearest = ship.getContainingLocation().getEntitiesWithTag(Tags.STABLE_LOCATION).stream()
                        .min(java.util.Comparator.comparingDouble(p -> Misc.getDistance(ship, p))).orElse(null);
                if (nearest == null || nearest.hasTag(Tags.NON_CLICKABLE) || !idle(ship)) {
                    dialog.getTextPanel().addPara("The deployment site is unavailable.");
                    dialog.getOptionPanel().clearOptions();
                    dialog.getOptionPanel().addOption("Leave", FAILSAFE_LEAVE);
                    return;
                }
            }
            super.optionSelected(text, data);
        }
    }

    // Keep the vanilla Limbo exception within the Persean Sector's map bounds.
    static boolean eligible(StarSystemAPI system, SectorEntityToken ship) {
        if (system == ship.getContainingLocation() || system.isDeepSpace()) return false;
        if (system.hasTag(OrionKnotChartPanelPlugin.WIDER_KNOT) || OdysseyExpanseSystem.isInside(system)
                || Misc.isOutsideSector(system.getLocation())) return false;
        if (system.hasTag(Tags.THEME_HIDDEN) && !"Limbo".equals(system.getBaseName())) return false;
        var anchor = system.getHyperspaceAnchor();
        return anchor != null && Misc.getStarSystemForAnchor(anchor) == system;
    }

    static void selectDestination(InteractionDialogAPI dialog, SectorEntityToken ship) {
        var intel = track(ship);
        var anchors = new ArrayList<SectorEntityToken>();
        for (var system : Global.getSector().getStarSystems())
            if (eligible(system, ship)) anchors.add(system.getHyperspaceAnchor());
        dialog.showCampaignEntityPicker("Dispatch " + ship.getName(), "Persean Sector destination", "Execute",
                Global.getSector().getPlayerFaction(), anchors, new BaseCampaignEntityPickerListener() {
            @Override public String getMenuItemNameOverrideFor(SectorEntityToken anchor) {
                return Misc.getStarSystemForAnchor(anchor).getNameWithLowercaseTypeShort();
            }
            @Override public String getSelectedTextOverrideFor(SectorEntityToken anchor) {
                return Misc.getStarSystemForAnchor(anchor).getNameWithLowercaseType();
            }
            @Override public void createInfoText(TooltipMakerAPI info, SectorEntityToken anchor) {
                var system = Misc.getStarSystemForAnchor(anchor);
                info.setParaSmallInsignia();
                info.addPara("Estimated travel time of %s days", 0f, Misc.getHighlightColor(),
                        Integer.toString(intel.computeTransitDays(system)));
                boolean free = system.getEntitiesWithTag(Tags.STABLE_LOCATION).stream()
                        .anyMatch(p -> !p.hasTag(Tags.NON_CLICKABLE));
                if (!free) info.addPara("Gate deployment will require a free stable location.", 3f);
            }
            @Override public boolean canConfirmSelection(SectorEntityToken anchor) {
                return anchors.contains(anchor) && idle(ship) && intel.getAction() == null;
            }
            @Override public void pickedEntity(SectorEntityToken anchor) {
                if (!canConfirmSelection(anchor)) return;
                var system = Misc.getStarSystemForAnchor(anchor);
                if (system == null || !eligible(system, ship)) return;
                intel.initiateDeparture(system);
                dialog.dismiss();
                Global.getSector().setPaused(false);
            }
        });
    }

    @Override public void optionMousedOver(String text, Object data) {}
    @Override public void advance(float amount) {}
    @Override public void backFromEngagement(EngagementResultAPI result) {}
    @Override public Object getContext() { return null; }
    @Override public Map<String, MemoryAPI> getMemoryMap() { return null; }
}
