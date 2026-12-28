package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin.DerelictShipData;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.PerShipData;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.ShipCondition;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.ShipRecoverySpecialData;
import com.fs.starfarer.api.util.Misc;

/** A single ring of recoverable derelicts outside Ish's orbit. */
final class CalvaryWrecks {
    private static final String PLACED = "$chief_navigator_calvary_wrecks_v1";
    private static final String RING = "$chief_navigator_calvary_wreck_ring_v1";
    private static final String SCARAB = "scarab_Experimental";
    private static final String ANUBIS = "anubis_Standard";

    private record Site(String suffix, String variant, float x, float y, float facing) {}

    // Leave a gap facing the southern jump point.
    private static final Site[] SITES = {
        new Site("scarab_1", SCARAB, -245f, -345f, 52f),
        new Site("anubis_1", ANUBIS, -490f, -45f, 337f),
        new Site("scarab_2", SCARAB, -260f, 320f, 119f),
        new Site("scarab_3", SCARAB, 155f, 445f, 228f),
        new Site("anubis_2", ANUBIS, 460f, 85f, 196f),
        new Site("scarab_4", SCARAB, 305f, -290f, 274f)
    };

    static void place(StarSystemAPI system, SectorEntityToken sleeper) {
        var memory = system.getMemoryWithoutUpdate();
        if (memory.getBoolean(RING)) return;
        boolean alreadyPlaced = memory.getBoolean(PLACED);
        var center = sleeper.getLocation();
        for (var site : SITES) {
            String id = CalvaryDiscovery.ID + "_wreck_" + site.suffix;
            var wreck = system.getEntityById(id);
            if (wreck == null) {
                // Old saves keep their original salvage, including any gaps left by recovery.
                if (alreadyPlaced) continue;
                wreck = create(system, id, site.variant);
                wreck.setFacing(site.facing);
            }
            wreck.setFixedLocation(center.x + site.x, center.y + site.y);
            wreck.setDiscoverable(null);
            wreck.setSensorProfile(null);
        }
        memory.set(PLACED, true);
        memory.set(RING, true);
    }

    private static SectorEntityToken create(StarSystemAPI system, String id, String variant) {
        PerShipData ship = new PerShipData(variant, ShipCondition.AVERAGE);
        var wreck = system.addCustomEntity(id, null, Entities.WRECK, Factions.NEUTRAL, new DerelictShipData(ship, false));
        wreck.getMemoryWithoutUpdate().set(MemFlags.SALVAGE_SEED, Misc.random.nextLong());

        ShipRecoverySpecialData recovery = new ShipRecoverySpecialData(null);
        recovery.storyPointRecovery = false;
        recovery.addShip(ship.clone());
        Misc.setSalvageSpecial(wreck, recovery);
        return wreck;
    }
}
