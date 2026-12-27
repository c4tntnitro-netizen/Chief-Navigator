package chiefnavigator.compat;

import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.impl.combat.threat.ThreatShipConstructionScript;

/** Link each super call only on the API that provides it. */
public class ThreatConstruction extends ThreatShipConstructionScript {
    protected static final float DEFAULT_CR = -1f;
    protected static final boolean HAS_SHIP_CR = supportsShipCR();

    // Both native constructors call spawnShip(). Probe once with spawning disabled,
    // so a failure during a real deployment can never cause a second attempt.
    private static boolean supportsShipCR() {
        try {
            new ThreatConstruction(null, DEFAULT_CR, null, 0f, 1f) {
                @Override protected void spawnShip() {}
            };
            return true;
        } catch (NoSuchMethodError legacy) {
            return false;
        }
    }

    public static ThreatConstruction create(String variant, ShipAPI source, float delay, float duration) {
        return HAS_SHIP_CR
                ? new ThreatConstruction(variant, DEFAULT_CR, source, delay, duration)
                : new ThreatConstruction(variant, source, delay, duration);
    }

    protected ThreatConstruction(String variant, ShipAPI source, float delay, float duration) {
        super(variant, source, delay, duration);
    }

    protected ThreatConstruction(String variant, float cr, ShipAPI source, float delay, float duration) {
        super(variant, cr, source, delay, duration);
    }
}
