package com.fs.starfarer.api.impl.combat.threat;

import com.fs.starfarer.api.combat.ShipAPI;

// Compile-only signatures for the bridge. Neither game JAR declares both overloads.
// This file and its class must stay outside the runtime JAR.
public class ThreatShipConstructionScript {
    protected ThreatShipConstructionScript(String variant, ShipAPI source, float delay, float duration) {}
    protected ThreatShipConstructionScript(String variant, float cr, ShipAPI source, float delay, float duration) {}
    protected void spawnShip() {}
}
