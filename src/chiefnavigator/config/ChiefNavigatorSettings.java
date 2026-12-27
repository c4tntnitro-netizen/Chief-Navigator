package chiefnavigator.config;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;

/** Live campaign settings; LunaLib remains optional at runtime. */
public final class ChiefNavigatorSettings {
    public static final String MOD_ID = "chief_navigator";
    public static final String TROY_FLEET_DP_LIMIT = "chiefNavigatorTroyFleetDPLimit";
    public static final int DEFAULT_TROY_FLEET_DP_LIMIT = 50;
    public static final int MIN_TROY_FLEET_DP_LIMIT = 1;
    public static final int MAX_TROY_FLEET_DP_LIMIT = 1000;
    public static final String SANZU_CLOUDS = "chiefNavigatorSanzuClouds";
    public static final boolean DEFAULT_SANZU_CLOUDS = true;
    public static final String CUSTOM_MUSIC = "chiefNavigatorCustomMusic";
    public static final String DISABLE_GENERATED_DESCRIPTIONS = "chiefNavigatorDisableGeneratedDescriptions";
    // Combat and campaign music controllers run every frame. Cache only with a live listener.
    private static Boolean campaignMusic;

    private ChiefNavigatorSettings() { }

    private static boolean lunaEnabled() {
        SettingsAPI settings = Global.getSettings();
        return settings != null && settings.getModManager() != null
                && settings.getModManager().isModEnabled("lunalib");
    }

    /** Re-read each time so a saved LunaLib change takes effect without reloading. */
    public static float getTroyFleetDPLimit() {
        try {
            if (!lunaEnabled()) return DEFAULT_TROY_FLEET_DP_LIMIT;
            // The separate bridge is resolved only after the enabled-mod check.
            Integer configured = ChiefNavigatorLunaSettings.getTroyFleetDPLimit();
            if (configured == null) return DEFAULT_TROY_FLEET_DP_LIMIT;
            return Math.max(MIN_TROY_FLEET_DP_LIMIT,
                    Math.min(MAX_TROY_FLEET_DP_LIMIT, configured));
        } catch (RuntimeException | LinkageError unavailable) {
            return DEFAULT_TROY_FLEET_DP_LIMIT;
        }
    }

    /** Whether Sanzu draws its cloud banks; on unless LunaLib turns it off. */
    public static boolean isSanzuCloudsEnabled() {
        return getBoolean(SANZU_CLOUDS, DEFAULT_SANZU_CLOUDS);
    }

    public static boolean isCustomMusicEnabled() {
        if (campaignMusic != null && Global.getSector() != null) return campaignMusic;
        return getBoolean(CUSTOM_MUSIC, true);
    }

    public static boolean useGeneratedDescriptions() {
        return !getBoolean(DISABLE_GENERATED_DESCRIPTIONS, false);
    }

    public static void listenForDescriptionChanges(Runnable refresh) {
        try {
            if (lunaEnabled()) ChiefNavigatorLunaSettings.listenForDescriptionChanges(refresh);
        } catch (RuntimeException | LinkageError unavailable) {
            // The saved preference is also checked on campaign load.
        }
    }

    private static boolean getBoolean(String key, boolean fallback) {
        try {
            if (!lunaEnabled()) return fallback;
            Boolean configured = ChiefNavigatorLunaSettings.getBoolean(key);
            return configured == null ? fallback : configured;
        } catch (RuntimeException | LinkageError unavailable) {
            return fallback;
        }
    }

    /** Install once across save loads. The callback must not capture a campaign. */
    public static void listenForMusicChanges(Runnable refresh) {
        campaignMusic = null;
        try {
            if (!lunaEnabled()) return;
            ChiefNavigatorLunaSettings.listenForMusicChanges(() -> {
                boolean enabled = getBoolean(CUSTOM_MUSIC, true);
                if (campaignMusic != null && campaignMusic == enabled) return;
                campaignMusic = enabled;
                refresh.run();
            });
            campaignMusic = getBoolean(CUSTOM_MUSIC, true);
        } catch (RuntimeException | LinkageError unavailable) {
            // Location changes and new battles still read the setting directly.
        }
    }
}
