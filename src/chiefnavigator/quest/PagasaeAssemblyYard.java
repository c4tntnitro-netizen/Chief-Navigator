package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;

/**
 * The orbital ship assembly yard drawn over the Pagasae Shipyard. The saved shipyard token
 * is kept; the yard is a separate sprite that stays centred on it and upright. Added once,
 * the first time the player is in Pagasae (or with Cambra Peregrini beside it), so campaigns
 * that already have the system get it too. No script runs for it.
 */
public final class PagasaeAssemblyYard {
    static final String VISUAL_ID = "chief_navigator_pagasae_assembly_yard";
    /** data/config/custom_entities.json; drawn 800 x 800. */
    static final String VISUAL_TYPE = "chief_navigator_orbital_assembly_yard";
    /** Clickable radius; the structure reaches about 380 units from its centre. */
    static final float YARD_RADIUS = 300f;
    /** From Pelias's surface. The old 380 would put the yard's rim against the planet. */
    static final float ORBIT_HEIGHT = 800f;
    static final float ORBIT_DAYS = 60f;
    static final String BELT = "$chief_navigator_pagasae_yard_belt_v1";

    private PagasaeAssemblyYard() { }

    static void ensure() {
        StarSystemAPI system = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.PAGASAE_ID);
        if (system == null) return;
        SectorEntityToken shipyard = system.getEntityById(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID);
        if (shipyard == null) return;

        if (system.getEntityById(VISUAL_ID) == null) placeYard(system, shipyard);
        // Older saves already have the yard. Keep the belt outside Cambra and clear of Pelias.
        if (!shipyard.getMemoryWithoutUpdate().getBoolean(BELT)) {
            system.addAsteroidBelt(shipyard, 90, 665f, 130f, 35f, 55f);
            shipyard.getMemoryWithoutUpdate().set(BELT, true);
        }
    }

    private static void placeYard(StarSystemAPI system, SectorEntityToken shipyard) {
        SectorEntityToken pelias = shipyard.getOrbitFocus();
        if (pelias != null) {
            shipyard.setCircularOrbitPointingDown(pelias,
                    Misc.getAngleInDegrees(pelias.getLocation(), shipyard.getLocation()),
                    pelias.getRadius() + ORBIT_HEIGHT, ORBIT_DAYS);
        }
        if (shipyard instanceof CustomCampaignEntityAPI) {
            ((CustomCampaignEntityAPI) shipyard).setRadius(YARD_RADIUS);
        }
        SectorEntityToken visual = system.addCustomEntity(
                VISUAL_ID, null, VISUAL_TYPE, Factions.NEUTRAL);
        visual.setCircularOrbit(shipyard, 0f, 0f, 100f);
        Global.getLogger(PagasaeAssemblyYard.class).info("Pagasae assembly yard placed.");
    }
}
