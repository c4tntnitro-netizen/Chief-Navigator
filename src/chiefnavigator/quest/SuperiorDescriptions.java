package chiefnavigator.quest;

import chiefnavigator.config.ChiefNavigatorSettings;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import java.util.Objects;

/** Keep the original and the chosen description independent of the live preference. */
final class SuperiorDescriptions {
    private static final String CHOICE = "$chief_navigator_superior_description";
    private static final String ORIGINAL = "$chief_navigator_original_description";

    static void install() {
        ChiefNavigatorSettings.listenForDescriptionChanges(SuperiorDescriptions::refresh);
        refresh();
    }

    static void assign(SectorEntityToken entity, String id) {
        var memory = entity.getMemoryWithoutUpdate();
        String prior = entity.getCustomDescriptionId();
        if (prior != null) memory.set(ORIGINAL, prior);
        memory.set(CHOICE, id);
        apply(entity, ChiefNavigatorSettings.useGeneratedDescriptions());
    }

    private static void refresh() {
        boolean enabled = ChiefNavigatorSettings.useGeneratedDescriptions();
        SuperiorColonyItem.useFlavor(enabled);
        var sector = Global.getSector();
        if (sector == null || sector.getStarSystems() == null) return;
        for (var system : sector.getStarSystems()) {
            if (system.getTags() == null || !system.getTags().contains(OrionKnotChartPanelPlugin.WIDER_KNOT)) continue;
            apply(system.getEntityById(system.getOptionalUniqueId() + "_salvage_0"), enabled);
            if (system.getTags().contains(GateHaulerDepot.ID)) apply(system.getEntityById(GateHaulerDepot.ID), enabled);
            for (var planet : system.getPlanets()) apply(planet, enabled);
        }
    }

    private static void apply(SectorEntityToken entity, boolean enabled) {
        if (entity == null) return;
        var memory = entity.getMemoryWithoutUpdate();
        String chosen = memory.getString(CHOICE);
        if (chosen == null) return;
        String original = memory.getString(ORIGINAL);
        String current = entity.getCustomDescriptionId();
        if (!chosen.equals(current) && !Objects.equals(original, current)) return;
        String target = enabled ? chosen : original;
        if (!Objects.equals(current, target)) entity.setCustomDescriptionId(target);
    }
}
