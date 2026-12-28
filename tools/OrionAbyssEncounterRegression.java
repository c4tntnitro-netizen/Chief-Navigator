package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.impl.campaign.enc.*;
import com.fs.starfarer.api.impl.campaign.terrain.HyperspaceAbyssPluginImpl;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.util.vector.Vector2f;
import static chiefnavigator.quest.OdysseyDuplicateJumpRegression.*;

/** Exercise the game's real encounter registry with points reporting deep Abyss. */
public final class OrionAbyssEncounterRegression {
    private static void checkPoint(EncounterPoint point, boolean blocked,
                                   List<EPEncounterCreator> originals) {
        int checked = 0;
        for (int i = 0; i < originals.size(); i++) {
            var original = originals.get(i);
            var current = EncounterManager.CREATORS.get(i);
            if (!(current instanceof OrionAbyssEncounterFilter)) {
                check(current == original, "Unrelated encounter creator changed");
                continue;
            }
            checked++;
            check(current.getId().equals(original.getId()), "Changed timeout ID");
            float weight = original.getFrequencyForPoint(null, point);
            check(weight > 0, "Control must allow " + original.getId());
            check(current.getFrequencyForPoint(null, point) == (blocked ? 0f : weight),
                    "Incorrect weight for " + original.getId() + " at " + point.loc);
            if (blocked) current.createEncounter(null, point);
        }
        check(checked == 4, "Expected only the four vanilla Abyss spawners");
    }

    public static void main(String[] args) throws Exception {
        var previousSector = Global.getSector();
        var previousSettings = Global.getSettings();
        var registry = EncounterManager.CREATORS;
        try {
            Global.setSettings(mock(SettingsAPI.class, (name, values) -> null));
            var originals = new ArrayList<>(registry);
            originals.add(new AbyssalLightEPEC() {}); // A modded subclass must survive.
            EncounterManager.CREATORS = new ArrayList<>(originals);
            OrionAbyssEncounterFilter.install();
            var first = List.copyOf(EncounterManager.CREATORS);
            OrionAbyssEncounterFilter.install();
            check(first.equals(EncounterManager.CREATORS), "Reload stacked filters");

            var hyper = new World(null);
            var alpha = new World(OdysseyExpanseSystem.SYSTEM_ID);
            alpha.memory.values.put(key("AUTHORED_SYSTEM_MARKER"), true);
            Global.setSector(mock(SectorAPI.class, (name, values) ->
                    name.equals("getStarSystems") ? List.of(alpha.system()) : null));
            var data = new HyperspaceAbyssPluginImpl.AbyssalEPData();
            data.depth = 10f;
            var point = new EncounterPoint("test", hyper.api, new Vector2f(),
                    HyperspaceAbyssPluginImpl.EP_TYPE_ABYSSAL);
            point.custom = data;
            var center = OdysseyExpanseSystem.getOdysseyHoleCenter();
            point.loc.set(center);
            checkPoint(point, true, originals);
            for (var site : OrionFrontier.layout("exclusion", List.of())) {
                point.loc.set(center.x + site.x(), center.y + site.y());
                checkPoint(point, true, originals);
            }
            point.loc.set(center.x + 30000f, center.y - 30000f);
            checkPoint(point, false, originals);
            point.loc.set(center);
            Global.setSector(mock(SectorAPI.class, (name, values) ->
                    name.equals("getStarSystems") ? List.of() : null));
            checkPoint(point, false, originals);
            System.out.println("PASS Orion Abyss exclusions, Superior, outside, reload and missing Knot");
        } finally {
            EncounterManager.CREATORS = registry;
            Global.setSector(previousSector);
            Global.setSettings(previousSettings);
            OdysseyExpanseSystem.invalidateSystemLookupCache();
        }
    }
}
