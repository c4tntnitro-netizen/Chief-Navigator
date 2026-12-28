package chiefnavigator.quest;

import chiefnavigator.quest.SuperiorHistory.Past;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.InstallableIndustryItemPlugin.InstallableItemDescriptionMode;
import com.fs.starfarer.api.campaign.impl.items.GenericSpecialItemPlugin;
import com.fs.starfarer.api.impl.campaign.econ.ResourceDepositsCondition;
import com.fs.starfarer.api.impl.campaign.econ.impl.BaseIndustry;
import com.fs.starfarer.api.impl.campaign.econ.impl.BaseInstallableItemEffect;
import com.fs.starfarer.api.impl.campaign.econ.impl.ItemEffectsRepo;
import com.fs.starfarer.api.impl.campaign.econ.impl.Mining;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Conditions;
import com.fs.starfarer.api.impl.campaign.ids.Items;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Installable Superior finds. The shared effect registry must never hold campaign objects. */
public final class SuperiorColonyItem extends GenericSpecialItemPlugin {
    private static final EnumMap<Model, String> ITEM_DESCRIPTIONS = new EnumMap<>(Model.class);
    private static final Map<String, Model> UPGRADES = new HashMap<>();

    enum Model {
        ARGENT(Past.MINING, Items.CATALYTIC_CORE, 4, "Increases refining output by %s units."),
        PERIHELION(Past.SURVEY, Items.CRYOARITHMETIC_ENGINE, 35,
                "Increases fleet size by %s on hot worlds and %s on worlds with extreme heat."),
        LIFELINE(Past.EVACUATION, Items.FULLERENE_SPOOL, 40, "Increases accessibility by %s."),
        TWIN_RING(Past.FUEL, Items.SYNCHROTRON, 4, "Increases fuel production by %s units."),
        PRINCIPAL(Past.COMMERCIAL, Items.DEALMAKER_HOLOSUITE, 65, "Increases colony income by %s."),
        ELYSIAN(Past.PARADISE, Items.SOIL_NANITES, 3, "Increases food production by %s units."),
        PRAETORIAN(Past.MILITARY, Items.DRONE_REPLICATOR, 75,
                "Increases ground defenses by %s and suppresses the effects of a decivilized subpopulation."),
        WILDTYPE(Past.PARK, Items.BIOFACTORY_EMBRYO, 3, "Increases light industry output by %s units."),

        // Random finds only. Keep the original eight guaranteed hub rewards.
        // Corrupted nanoforges stay vanilla. Keep the existing pristine-based save ID.
        NONBARYONIC(null, Items.PRISTINE_NANOFORGE, 4,
                "Increases heavy industry output by %s units and ship and weapon quality by %s. "
                        + "Causes pollution on habitable worlds that becomes permanent over time."),
        DAWNSTAR(null, Items.ORBITAL_FUSION_LAMP, 8,
                "Counters cold and poor light. Raises the temperature on warmer worlds. Requires %s units of volatiles."),
        DUPLEX(null, Items.CORONAL_PORTAL, 2,
                "Allows %s additional industries when demand for %s units of transplutonics is fully met."),
        MOHO(null, Items.MANTLE_BORE, 4,
                "Increases production of ore, transplutonic ore and organics by %s units each."),
        TEMPEST(null, Items.PLASMA_DYNAMO, 4, "Increases volatiles production by %s units.");

        static final int EXTREME_HEAT = 125;
        static final int NONBARYONIC_QUALITY = 65;
        final Past past;
        final String original, id, effect;
        final int bonus;

        Model(Past past, String original, int bonus, String effect) {
            this.past = past;
            this.original = original;
            this.id = "chief_navigator_superior_" + original;
            this.bonus = bonus;
            this.effect = effect;
        }
    }

    static Model upgradeFor(String original) {
        return UPGRADES.get(original);
    }

    public static void register() {
        for (var model : Model.values()) {
            UPGRADES.put(model.original, model);
            var effect = new Effect(model);
            ItemEffectsRepo.ITEM_EFFECTS.put(model.id, effect);
            // Keep the special_items.csv text before LunaLib can switch the spec to vanilla.
            ITEM_DESCRIPTIONS.putIfAbsent(model, effect.spec.getDesc());
        }
    }

    static void useFlavor(boolean enabled) {
        var settings = Global.getSettings();
        ITEM_DESCRIPTIONS.forEach((model, description) -> settings.getSpecialItemSpec(model.id)
                .setDesc(enabled ? description : settings.getSpecialItemSpec(model.original).getDesc()));
    }

    private static final class Effect extends BaseInstallableItemEffect {
        private final Model model;

        Effect(Model model) {
            super(model.id);
            this.model = model;
        }

        @Override
        public String[] getSimpleReqs(Industry industry) {
            return ItemEffectsRepo.ITEM_EFFECTS.get(model.original).getRequirements(industry).toArray(String[]::new);
        }

        @Override public String getSpecialNotesName() {
            return ItemEffectsRepo.ITEM_EFFECTS.get(model.original).getSpecialNotesName();
        }

        @Override public List<String> getSpecialNotes(Industry industry) {
            return ItemEffectsRepo.ITEM_EFFECTS.get(model.original).getSpecialNotes(industry);
        }

        @Override public Set<String> getConditionsRelatedToRequirements(Industry industry) {
            return ItemEffectsRepo.ITEM_EFFECTS.get(model.original).getConditionsRelatedToRequirements(industry);
        }

        @Override
        public void apply(Industry industry) {
            var market = industry.getMarket();
            String name = spec.getName();
            switch (model) {
                case LIFELINE -> market.getAccessibilityMod().modifyFlat(id, model.bonus / 100f, name);
                case PRINCIPAL -> market.getIncomeMult().modifyPercent(id, model.bonus, name);
                case PERIHELION -> {
                    int percent = market.hasCondition(Conditions.VERY_HOT) ? Model.EXTREME_HEAT
                            : market.hasCondition(Conditions.HOT) ? model.bonus : 0;
                    market.getStats().getDynamic().getMod(Stats.COMBAT_FLEET_SIZE_MULT)
                            .modifyFlat(id, percent / 100f, name);
                }
                case PRAETORIAN -> {
                    market.getStats().getDynamic().getMod(Stats.GROUND_DEFENSES_MOD)
                            .modifyMult(id, 1f + model.bonus / 100f, name);
                    for (var condition : ItemEffectsRepo.DRONE_REPLICATOR_CONDITIONS)
                        market.suppressCondition(condition);
                }
                case NONBARYONIC -> {
                    industry.getSupplyBonus().modifyFlat(id, model.bonus, name);
                    market.getStats().getDynamic().getMod(Stats.PRODUCTION_QUALITY_MOD)
                            .modifyFlat(id, Model.NONBARYONIC_QUALITY / 100f, name);
                }
                case MOHO, TEMPEST -> mining(industry, true);
                case DUPLEX -> {
                    if (industry instanceof BaseIndustry base) {
                        base.demand(id, Commodities.RARE_METALS, ItemEffectsRepo.CORONAL_TAP_TRANSPLUTONICS, name);
                        var slots = market.getStats().getDynamic().getMod(Stats.MAX_INDUSTRIES);
                        int demand = base.getDemand(Commodities.RARE_METALS).getQuantity().getModifiedInt();
                        if (market.getCommodityData(Commodities.RARE_METALS).getAvailable() >= demand)
                            slots.modifyFlat(id, model.bonus, name);
                        else slots.unmodifyFlat(id);
                    }
                }
                case DAWNSTAR -> DawnstarLamp.apply(industry, name);
                default -> industry.getSupplyBonus().modifyFlat(id, model.bonus, name);
            }
        }

        @Override
        public void unapply(Industry industry) {
            var market = industry.getMarket();
            switch (model) {
                case LIFELINE -> market.getAccessibilityMod().unmodifyFlat(id);
                case PRINCIPAL -> market.getIncomeMult().unmodifyPercent(id);
                case PERIHELION -> market.getStats().getDynamic().getMod(Stats.COMBAT_FLEET_SIZE_MULT).unmodifyFlat(id);
                case PRAETORIAN -> {
                    market.getStats().getDynamic().getMod(Stats.GROUND_DEFENSES_MOD).unmodifyMult(id);
                    for (var condition : ItemEffectsRepo.DRONE_REPLICATOR_CONDITIONS)
                        market.unsuppressCondition(condition);
                }
                case NONBARYONIC -> {
                    industry.getSupplyBonus().unmodifyFlat(id);
                    market.getStats().getDynamic().getMod(Stats.PRODUCTION_QUALITY_MOD).unmodifyFlat(id);
                }
                case MOHO, TEMPEST -> mining(industry, false);
                case DUPLEX -> {
                    if (industry instanceof BaseIndustry base) base.demand(id, Commodities.RARE_METALS, 0, null);
                    market.getStats().getDynamic().getMod(Stats.MAX_INDUSTRIES).unmodifyFlat(id);
                }
                case DAWNSTAR -> DawnstarLamp.unapply(industry);
                default -> industry.getSupplyBonus().unmodifyFlat(id);
            }
        }

        private void mining(Industry industry, boolean apply) {
            if (!(industry instanceof BaseIndustry base)) return;
            var market = base.getMarket();
            var resources = model == Model.MOHO ? ItemEffectsRepo.MANTLE_BORE_COMMODITIES
                    : ItemEffectsRepo.PLASMA_DYNAMO_COMMODITIES;
            for (String resource : resources) {
                boolean present = apply && market.getConditions().stream()
                        .anyMatch(c -> resource.equals(ResourceDepositsCondition.COMMODITY.get(c.getId())));
                base.supply(id, resource, present ? model.bonus : 0, spec.getName());
            }
            // Mining.setSpecialItem clears its plasma net on removal, but only starts it for the vanilla ID.
            var planet = market.getPlanetEntity();
            if (apply && model == Model.TEMPEST && base instanceof Mining mine && planet != null
                    && market.isInEconomy() && market.getIndustry(base.getId()) == base
                    && planet.getSpec().getShieldTexture2() == null) mine.applyVisuals(planet);
        }

        @Override
        protected void addItemDescriptionImpl(Industry industry, TooltipMakerAPI text, SpecialItemData data,
                                               InstallableItemDescriptionMode mode, String pre, float pad) {
            String[] values = switch (model) {
                case LIFELINE, PRINCIPAL, PRAETORIAN -> new String[]{model.bonus + "%"};
                case PERIHELION -> new String[]{model.bonus + "%", Model.EXTREME_HEAT + "%"};
                case NONBARYONIC -> new String[]{String.valueOf(model.bonus), Model.NONBARYONIC_QUALITY + "%"};
                case DUPLEX -> new String[]{String.valueOf(model.bonus),
                        String.valueOf(ItemEffectsRepo.CORONAL_TAP_TRANSPLUTONICS)};
                default -> new String[]{String.valueOf(model.bonus)};
            };
            text.addPara(pre + model.effect, pad, Misc.getHighlightColor(), values);
        }
    }
}
