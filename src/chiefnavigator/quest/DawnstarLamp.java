package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.MarketConditionAPI;
import com.fs.starfarer.api.impl.campaign.FusionLampEntityPlugin;
import com.fs.starfarer.api.impl.campaign.econ.impl.BaseIndustry;
import com.fs.starfarer.api.impl.campaign.econ.impl.ItemEffectsRepo;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Conditions;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Industries;
import com.fs.starfarer.api.util.Misc;

import static chiefnavigator.quest.SuperiorColonyItem.Model.DAWNSTAR;

/** PopulationAndInfrastructure only creates a lamp and changes temperature for the stock item ID. */
final class DawnstarLamp implements EveryFrameScript {
    private static final String KEY = "$chief_navigator_dawnstar";
    private final MarketAPI market;
    private SectorEntityToken lamp;
    private MarketConditionAPI heat;
    private boolean suppressedHeat, done;
    private float shortage;

    private DawnstarLamp(MarketAPI market) {
        this.market = market;
    }

    static void apply(Industry industry, String name) {
        if (!(industry instanceof BaseIndustry base)) return;
        MarketAPI market = base.getMarket();
        base.demand(DAWNSTAR.id, Commodities.VOLATILES, DAWNSTAR.bonus, name);
        int demand = base.getDemand(Commodities.VOLATILES).getQuantity().getModifiedInt();
        int available = market.getCommodityData(Commodities.VOLATILES).getAvailable();
        float shortage = demand <= 0 ? 0f : Math.max(0f, 1f - (float) available / demand);
        float hazard = Math.round(shortage * ItemEffectsRepo.FUSION_LAMP_SHORTAGE_HAZARD * 100f) / 100f;
        if (hazard > 0f) market.getHazard().modifyFlat(DAWNSTAR.id, hazard, name + " volatiles shortage");
        else market.getHazard().unmodifyFlat(DAWNSTAR.id);
        for (String condition : ItemEffectsRepo.FUSION_LAMP_CONDITIONS) market.suppressCondition(condition);

        // Industry previews and economic reapplication must never create another orbit.
        if (!market.isInEconomy() || market.getIndustry(Industries.POPULATION) != base
                || market.getContainingLocation() == null) return;
        var memory = market.getMemoryWithoutUpdate();
        DawnstarLamp state = (DawnstarLamp) memory.get(KEY);
        if (state == null) {
            state = new DawnstarLamp(market);
            memory.set(KEY, state);
            market.getContainingLocation().addScript(state);
        }
        state.shortage = shortage;
        state.applyHeat();
        if (state.lamp != null) state.updateLight();
    }

    static void unapply(Industry industry) {
        if (!(industry instanceof BaseIndustry base)) return;
        base.demand(DAWNSTAR.id, Commodities.VOLATILES, 0, null);
        MarketAPI market = base.getMarket();
        market.getHazard().unmodifyFlat(DAWNSTAR.id);
        for (String condition : ItemEffectsRepo.FUSION_LAMP_CONDITIONS) market.unsuppressCondition(condition);
        if (market.getIndustry(Industries.POPULATION) == base
                && market.getMemoryWithoutUpdate().get(KEY) instanceof DawnstarLamp state) state.removeHeat();
    }

    // A replacement stock lamp reads the climate in setSpecialItem(), before the next frame.
    // Undo heat synchronously, reusing the same condition across industry recalculations.
    private void applyHeat() {
        if (heat != null && market.hasSpecificCondition(heat.getIdForPluginModifications())) return;
        if (market.hasCondition(Conditions.COLD) || market.hasCondition(Conditions.VERY_COLD)
                || market.hasCondition(Conditions.VERY_HOT)) return;
        boolean hot = market.hasCondition(Conditions.HOT);
        suppressedHeat = hot && !market.isConditionSuppressed(Conditions.HOT);
        if (suppressedHeat) market.suppressCondition(Conditions.HOT);
        String id = hot ? Conditions.VERY_HOT : Conditions.HOT;
        if (heat == null || !id.equals(heat.getId())) {
            heat = market.getSpecificCondition(market.addCondition(id));
        } else {
            market.addCondition(heat);
            market.reapplyCondition(heat.getIdForPluginModifications());
        }
    }

    private void removeHeat() {
        if (heat != null && market.getSpecificCondition(heat.getIdForPluginModifications()) == heat)
            market.removeSpecificCondition(heat.getIdForPluginModifications());
        if (suppressedHeat) market.unsuppressCondition(Conditions.HOT);
        suppressedHeat = false;
    }

    private void updateLight() {
        lamp.getMemoryWithoutUpdate().set(FusionLampEntityPlugin.VOLATILES_SHORTAGE_KEY, shortage);
    }

    // As with the stock LampRemover, wait until the actual slot has changed. unapply()
    // also runs during normal economic updates with the same item still installed.
    @Override public void advance(float amount) {
        Industry population = market.getIndustry(Industries.POPULATION);
        var item = population == null ? null : population.getSpecialItem();
        if (!market.isInEconomy() || item == null || !DAWNSTAR.id.equals(item.getId())) {
            done = true;
            market.getMemoryWithoutUpdate().unset(KEY);
            if (lamp != null) Misc.fadeAndExpire(lamp);
            removeHeat();
            return;
        }
        if (lamp != null) return;
        SectorEntityToken focus = market.getPlanetEntity();
        if (focus == null) focus = market.getPrimaryEntity();
        if (focus == null || focus.getContainingLocation() == null) return;
        lamp = focus.getContainingLocation().addCustomEntity(null, null, Entities.FUSION_LAMP, market.getFactionId());
        float radius = focus.getRadius() + 100f;
        lamp.setCircularOrbit(focus, 0f, radius, radius / 15f);
        updateLight();
    }

    @Override public boolean isDone() { return done; }
    @Override public boolean runWhilePaused() { return false; }
}
