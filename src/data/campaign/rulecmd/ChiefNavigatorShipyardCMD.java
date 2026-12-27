package data.campaign.rulecmd;

import chiefnavigator.quest.PagasaeShipyard;
import chiefnavigator.quest.PagasaeShipyard.Material;
import chiefnavigator.quest.PagasaeShipyard.Order;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomProductionPickerDelegateImpl;
import com.fs.starfarer.api.campaign.CoreUITabId;
import com.fs.starfarer.api.campaign.FactionProductionAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.impl.campaign.RuleBasedInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireBest;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Native production picker and storage tabs, reached only from the Pagasae site dialog. */
public final class ChiefNavigatorShipyardCMD extends BaseCommandPlugin {
    private static final String MENU = "ChiefNavigatorShipyardMenu";
    private static final String CONFIRM = "chief_navigator_yard_confirm";

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog,
            List<Token> params, Map<String, MemoryAPI> memoryMap) {
        if (params.isEmpty() || dialog == null || !PagasaeShipyard.canUse(dialog.getInteractionTarget())) {
            return false;
        }
        String action = params.get(0).getString(memoryMap);
        if ("available".equals(action)) return true;
        if (!(dialog.getPlugin() instanceof RuleBasedInteractionDialogPluginImpl plugin)) return false;
        var yard = new PagasaeShipyard(dialog.getInteractionTarget());
        switch (action) {
            case "stock" -> {
                plugin.setCustom1(null);
                showMaterials(dialog, yard, null);
            }
            case "cargo", "fleet" -> {
                var tab = "cargo".equals(action) ? CoreUITabId.CARGO : CoreUITabId.FLEET;
                PagasaeShipyard.openStorage(dialog, tab, () -> FireBest.fire(null, dialog, memoryMap, MENU));
            }
            case "pick" -> {
                plugin.setCustom1(null);
                dialog.showCustomProductionPicker(new Picker(yard.capacity(), dialog, plugin));
            }
            case "quote" -> {
                if (!(plugin.getCustom1() instanceof Order order)) return false;
                for (var entry : order.hulls().entrySet()) {
                    String name = Global.getSettings().getHullSpec(entry.getKey()).getNameWithDesignationWithDashClass();
                    dialog.getTextPanel().addPara(entry.getValue() + " x " + name, Misc.getHighlightColor());
                }
                showMaterials(dialog, yard, order);
                dialog.getOptionPanel().setEnabled(CONFIRM, order.batches() <= yard.capacity());
            }
            case "build" -> {
                Object pending = plugin.getCustom1();
                plugin.setCustom1(null);
                boolean built = pending instanceof Order order && yard.build(order);
                FireBest.fire(null, dialog, memoryMap, built ? "ChiefNavigatorShipyardBuilt" : "ChiefNavigatorShipyardFailed");
            }
            default -> { return false; }
        }
        return true;
    }

    private static void showMaterials(InteractionDialogAPI dialog, PagasaeShipyard yard, Order order) {
        var faction = Global.getSector().getPlayerFaction();
        var costs = dialog.getTextPanel().addCostPanel(order == null
                ? "Materials in storage and fleet cargo" : "Materials required (available)",
                67f, faction.getColor(), faction.getDarkUIColor());
        costs.setNumberOnlyMode(true);
        costs.setWithBorder(false);
        costs.setAlignment(Alignment.LMID);
        for (Material material : Material.values()) {
            int have = yard.available(material);
            if (order == null) {
                costs.addCost(material.id, have, faction.getColor());
            } else {
                int need = order.batches() * material.units;
                costs.addCost(material.id, need + " (" + have + ")",
                        need > have ? Misc.getNegativeHighlightColor() : faction.getColor());
            }
        }
        costs.update();
    }

    static final class Picker extends BaseCustomProductionPickerDelegateImpl {
        private final int capacity;
        private final InteractionDialogAPI dialog;
        private final RuleBasedInteractionDialogPluginImpl plugin;
        private final Set<String> ships = PagasaeShipyard.blueprints();

        Picker(int capacity, InteractionDialogAPI dialog, RuleBasedInteractionDialogPluginImpl plugin) {
            this.capacity = capacity;
            this.dialog = dialog;
            this.plugin = plugin;
        }

        @Override public Set<String> getAvailableShipHulls() { return ships; }
        @Override public Set<String> getAvailableFighters() { return Set.of(); }
        @Override public Set<String> getAvailableWeapons() { return Set.of(); }
        @Override public boolean isUseCreditSign() { return false; }
        @Override public float getMaximumValue() { return capacity; }
        @Override public String getCustomOrderLabelOverride() { return "Pagasae Shipyard"; }
        @Override public String getMaximumOrderValueLabelOverride() { return "Material batches available"; }
        @Override public String getCurrentOrderValueLabelOverride() { return "Material batches required"; }
        @Override public String getItemGoesOverMaxValueStringOverride() { return "Insufficient construction materials"; }

        @Override
        public int getCostOverride(Object item) {
            return item instanceof ShipHullSpecAPI hull ? PagasaeShipyard.batches(hull) : -1;
        }

        @Override
        public void notifyProductionSelected(FactionProductionAPI production) {
            Order order = PagasaeShipyard.quote(production);
            if (order == null) return;
            plugin.setCustom1(order);
            FireBest.fire(null, dialog, plugin.getMemoryMap(), "ChiefNavigatorShipyardQuote");
        }
    }
}
