package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import java.awt.Color;

/** Pagasae's native backdrop and the moving stars drawn over it. */
final class PagasaeCloudDecks implements EveryFrameScript {
    // Retain the retired texture and deck ID for saves that still reference them.
    static final String VISUAL_ID = "chief_navigator_pagasae_cloud_decks";
    static final String RETIRED_BACKGROUND = "graphics/backgrounds/chief_navigator_pagasae_cloud_floor_v1.jpg";
    static final String BACKGROUND = "graphics/backgrounds/chief_navigator_pagasae_nebula_v4_2048.png";
    static final int TEXTURE_SIZE = 2048;
    private static final Color DIM_STARS = new Color(191, 191, 191, 140);
    private final StarSystemAPI system;

    private PagasaeCloudDecks(StarSystemAPI system) { this.system = system; }

    static void ensureBackground(StarSystemAPI system) {
        if (system == null) return;
        if (!BACKGROUND.equals(system.getBackgroundTextureFilename())) {
            system.setBackgroundTextureFilename(BACKGROUND);
        }
        if (!system.isCurrentLocation()) return;
        SectorAPI sector = Global.getSector();
        if (!sector.hasTransientScript(PagasaeCloudDecks.class)) {
            sector.addTransientScript(new PagasaeCloudDecks(system));
        }
    }

    @Override public boolean isDone() { return !system.isCurrentLocation(); }
    @Override public boolean runWhilePaused() { return true; }

    @Override public void advance(float amount) {
        if (isDone() || !BACKGROUND.equals(system.getBackgroundTextureFilename())) return;
        centerBackground(system);
        // Only the moving particles change. The stars in the image retain their light.
        system.getBackgroundParticleColorShifter().shift(VISUAL_ID, DIM_STARS, 0.15f, 0.5f, 1f);
    }

    static void centerBackground(StarSystemAPI system) {
        // Texture replacement on first draw randomizes the offset. Center the
        // visible crop in virtual pixels even after a reload or a UI scale change.
        SettingsAPI settings = Global.getSettings();
        float w = settings.getScreenWidth(), h = settings.getScreenHeight();
        float side = Math.max(Math.max(w, h), TEXTURE_SIZE / settings.getScreenScaleMult());
        system.setBackgroundOffset((side - w) * 0.5f, (side - h) * 0.5f);
    }

    static void onLoad() {
        StarSystemAPI system = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.PAGASAE_ID);
        if (system == null) return;
        ensureBackground(system);
        OdysseyExpanseSystem.updatePagasaeWorlds(system);
        SectorEntityToken decks = system.getEntityById(VISUAL_ID);
        if (decks != null) system.removeEntity(decks);
    }
}
