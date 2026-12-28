package chiefnavigator.quest;

import com.fs.starfarer.api.impl.campaign.enc.AbyssalLightDwellerEPEC;
import com.fs.starfarer.api.impl.campaign.enc.AbyssalLightEPEC;
import com.fs.starfarer.api.impl.campaign.enc.AbyssalRogueStellarObjectDireHintsEPEC;
import com.fs.starfarer.api.impl.campaign.enc.AbyssalRogueStellarObjectEPEC;
import com.fs.starfarer.api.impl.campaign.enc.EPEncounterCreator;
import com.fs.starfarer.api.impl.campaign.enc.EncounterManager;
import com.fs.starfarer.api.impl.campaign.enc.EncounterPoint;
import com.fs.starfarer.api.impl.campaign.terrain.HyperspaceAbyssPluginImpl;

/**
 * The Abyss listener generates points using its own depth, bypassing the Knot's
 * terrain override. Check the actual spawn location when vanilla rolls an encounter.
 * The registry is shared across saves, so never keep campaign objects here.
 */
final class OrionAbyssEncounterFilter implements EPEncounterCreator {
    private final EPEncounterCreator original;

    private OrionAbyssEncounterFilter(EPEncounterCreator original) {
        this.original = original;
    }

    static void install() {
        var creators = EncounterManager.CREATORS;
        for (int i = 0; i < creators.size(); i++) {
            EPEncounterCreator creator = creators.get(i);
            // Exact matches leave other mods' subclasses and previous installations alone.
            Class<?> type = creator.getClass();
            if (type == AbyssalLightEPEC.class || type == AbyssalLightDwellerEPEC.class
                    || type == AbyssalRogueStellarObjectEPEC.class
                    || type == AbyssalRogueStellarObjectDireHintsEPEC.class) {
                creators.set(i, new OrionAbyssEncounterFilter(creator));
            }
        }
    }

    private static boolean blocked(EncounterPoint point) {
        return HyperspaceAbyssPluginImpl.EP_TYPE_ABYSSAL.equals(point.type)
                && point.where.isHyperspace() && OdysseyExpanseSystem.isInSavedKnot(point.loc);
    }

    @Override public float getFrequencyForPoint(EncounterManager manager, EncounterPoint point) {
        return blocked(point) ? 0f : original.getFrequencyForPoint(manager, point);
    }

    @Override public void createEncounter(EncounterManager manager, EncounterPoint point) {
        if (!blocked(point)) original.createEncounter(manager, point);
    }

    @Override public String getId() { return original.getId(); }
    @Override public float getPointTimeoutMin() { return original.getPointTimeoutMin(); }
    @Override public float getPointTimeoutMax() { return original.getPointTimeoutMax(); }
    @Override public float getCreatorTimeoutMin() { return original.getCreatorTimeoutMin(); }
    @Override public float getCreatorTimeoutMax() { return original.getCreatorTimeoutMax(); }
}
