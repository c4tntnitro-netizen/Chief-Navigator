package data.missions.chief_navigator_voss_reinforcement_test;

import java.awt.Color;
import java.util.List;

import org.lwjgl.util.vector.Vector2f;


import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetGoal;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.mission.MissionDefinitionAPI;
import com.fs.starfarer.api.mission.MissionDefinitionPlugin;
import com.fs.starfarer.api.util.Misc;

/**
 * Test mission for CN-051: attacking an Expeditionary Fleet salvage convoy starts a
 * one-minute countdown, shown with vanilla's ship status display in the bottom-left
 * HUD. When it runs out, Admiral Voss's Expeditionary Armada enters from the enemy edge.
 * At the start Sinni reports the convoy's call for reinforcements in the combat message log
 * (top left); she calls the armada at thirty and ten seconds, and when it
 * arrives Combat Chatter's intro splash flashes the Hegemony sigil and the fleet's name.
 */
public class MissionDefinition implements MissionDefinitionPlugin {
    private static final float ARRIVAL_AT = 60f;
    private static final float STAGGER = 0.4f;
    private static final float MAP_HALF = 6000f;
    private static final String STATUS_KEY = "chief_navigator_voss_reinforcement_timer";
    private static final String STATUS_ICON = "graphics/icons/tactical/cr_tactical.png";
    private static final String SINNI = "Sinni";
    private static final String SINNI_CALL = "\"Convoy is calling for reinforcements!\"";
    private static final String SINNI_THIRTY = "\"Large enemy formation inbound! Thirty Seconds!\"";
    private static final String SINNI_TEN = "\"Enemy Armada! Ten seconds!\"";
    // Combat Chatter's intro splash when the armada arrives: Hegemony sigil and fleet name.
    private static final String ARMADA_NAME = "Hegemony Armada - 5th Expeditionary Fleet";
    private static final String HEGEMONY_SIGIL = "graphics/factions/crest_hegemony.png";
    public void defineMission(MissionDefinitionAPI api) {
        api.initFleet(FleetSide.PLAYER, "ISS", FleetGoal.ATTACK, false);
        api.initFleet(FleetSide.ENEMY, "HSS", FleetGoal.ATTACK, true);
        api.setFleetTagline(FleetSide.PLAYER, "Convoy raiders");
        api.setFleetTagline(FleetSide.ENEMY, "Expeditionary salvage convoy");
        api.addBriefingItem("Attack the salvage convoy.");
        api.addBriefingItem("Admiral Voss's armada arrives one minute into the battle. The countdown is in the bottom left. TODO");

        api.addToFleet(FleetSide.PLAYER, "eagle_Assault", FleetMemberType.SHIP, "ISS Wayfinder", true);
        api.addToFleet(FleetSide.PLAYER, "falcon_CS", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);

        api.addToFleet(FleetSide.ENEMY, "shepherd_Frontier", FleetMemberType.SHIP, true);
        api.addToFleet(FleetSide.ENEMY, "buffalo_hegemony_Standard", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "buffalo_hegemony_Standard", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "mudskipper_Standard", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "lasher_CS", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "lasher_CS", FleetMemberType.SHIP, false);

        api.initMap(-MAP_HALF, MAP_HALF, -MAP_HALF, MAP_HALF);

        api.addPlugin(new BaseEveryFrameCombatPlugin() {
            private final String[] armada = new String[] {
                    "legion_xiv_Elite", "onslaught_xiv_Elite",
                    "dominator_XIV_Elite", "dominator_XIV_Elite",
                    "eagle_xiv_Elite", "eagle_xiv_Elite", "falcon_xiv_Elite",
                    "enforcer_XIV_Elite", "enforcer_XIV_Elite" };

            private CombatEngineAPI engine;
            private float elapsed = 0f;
            private boolean called = false;
            private boolean warnedThirty = false;
            private boolean warned = false;
            private boolean arriving = false;
            private int spawned = 0;
            private float spawnTimer = 0f;

            public void init(CombatEngineAPI engine) {
                this.engine = engine;
                // Keep the fight open until the armada has arrived.
                engine.setDoNotEndCombat(true);
            }

            public void advance(float amount, List events) {
                if (engine == null) return;
                if (!arriving) showCountdown();
                if (engine.isPaused()) return;
                elapsed += amount;

                if (!called) {
                    called = true;
                    Global.getSoundPlayer().playUISound("cr_allied_warning", 1f, 1f);
                    sinniSays(SINNI_CALL);
                }
                if (!warnedThirty && elapsed >= ARRIVAL_AT - 30f) {
                    warnedThirty = true;
                    sinniSays(SINNI_THIRTY);
                }
                if (!warned && elapsed >= ARRIVAL_AT - 10f) {
                    warned = true;
                    sinniSays(SINNI_TEN);
                }
                if (!arriving && elapsed >= ARRIVAL_AT) {
                    arriving = true;
                    chiefnavigator.quest.ChatterIntroSplash.show(
                            ARMADA_NAME, HEGEMONY_SIGIL, "hegemony", this);
                }
                if (arriving && spawned < armada.length) {
                    spawnTimer -= amount;
                    if (spawnTimer <= 0f) {
                        spawnTimer = STAGGER;
                        spawnNext();
                    }
                    if (spawned >= armada.length) engine.setDoNotEndCombat(false);
                }
            }

            /** One line from Sinni in the combat message log, her name in her signal red. */
            private void sinniSays(String line) {
                Color name = Global.getSettings().getColor("chiefNavigatorSinniOptionColor");
                if (name == null) name = Misc.getHighlightColor();
                engine.getCombatUI().addMessage(1, new Object[] {
                        name, SINNI, Misc.getTextColor(), ": " + line });
            }

            /** Vanilla ship status line in the bottom-left HUD, counting down unpaused combat time. */
            private void showCountdown() {
                if (engine.getPlayerShip() == null) return;
                int left = (int) Math.ceil(Math.max(0f, ARRIVAL_AT - elapsed));
                String time = (left / 60) + ":" + (left % 60 < 10 ? "0" : "") + (left % 60);
                engine.maintainStatusForPlayerShip(STATUS_KEY, STATUS_ICON,
                        "Voss's armada", "arrives in " + time, true);
            }

            /** One armada ship enters from the enemy edge, spread across it, heading in. */
            private void spawnNext() {
                int index = spawned++;
                float spacing = (MAP_HALF * 1.6f) / armada.length;
                float x = -MAP_HALF * 0.8f + spacing * (index + 0.5f);
                Vector2f loc = new Vector2f(x, MAP_HALF - 400f);
                float facing = 270f;
                CombatFleetManagerAPI fleet = engine.getFleetManager(FleetSide.ENEMY);
                ShipAPI ship = fleet.spawnShipOrWing(armada[index], loc, facing, 1.5f);
                if (ship == null) return;
                Vector2f push = Misc.getUnitVectorAtDegreeAngle(facing);
                push.scale(ship.getMaxSpeed());
                ship.getVelocity().set(push);
            }
        });
    }
}
