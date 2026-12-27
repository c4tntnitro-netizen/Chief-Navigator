package data.missions.chief_navigator_qship_test;

import java.awt.Color;
import java.util.ArrayList;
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
 * Test mission: Task Force Peregrinus Q-ships. The enemy fleet is a supply convoy of decoy
 * freighters. When a player ship closes on one, or it takes hull damage, the decoy blows
 * apart and a Peregrini warship takes its place: Atlas freighters hide an Eagle or a
 * Falcon, Colossus haulers hide an Enforcer.
 */
public class MissionDefinition implements MissionDefinitionPlugin {
    /** Edge-to-edge distance at which a player ship springs a decoy. */
    private static final float CONTACT_RANGE = 600f;
    /** A decoy below this hull level springs at once. */
    private static final float DAMAGE_TRIGGER = 0.98f;
    private static final float REVEAL_FADE = 0.8f;

    public void defineMission(MissionDefinitionAPI api) {
        api.initFleet(FleetSide.PLAYER, "ISS", FleetGoal.ATTACK, false);
        api.initFleet(FleetSide.ENEMY, "HSS", FleetGoal.ATTACK, true);
        api.setFleetTagline(FleetSide.PLAYER, "Convoy raiders");
        api.setFleetTagline(FleetSide.ENEMY, "Supply convoy");
        api.addBriefingItem("Close on the convoy's freighters.");
        api.addBriefingItem("Each freighter is a Task Force Peregrinus Q-ship. Contact or hull damage reveals the warship inside. TODO");

        api.addToFleet(FleetSide.PLAYER, "eagle_Assault", FleetMemberType.SHIP, "ISS Wayfinder", true);
        api.addToFleet(FleetSide.PLAYER, "falcon_CS", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);

        api.addToFleet(FleetSide.ENEMY, "atlas_Standard", FleetMemberType.SHIP, true);
        api.addToFleet(FleetSide.ENEMY, "atlas_Standard", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "colossus_Standard", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "colossus_Standard", FleetMemberType.SHIP, false);

        api.initMap(-6000f, 6000f, -6000f, 6000f);

        api.addPlugin(new BaseEveryFrameCombatPlugin() {
            private final Color blastColor = new Color(255, 170, 90, 255);
            private final Color textColor = new Color(255, 200, 80, 255);

            private CombatEngineAPI engine;
            private int atlasCount = 0;
            private final List sprung = new ArrayList();
            private final List reveals = new ArrayList();

            public void init(CombatEngineAPI engine) {
                this.engine = engine;
            }

            public void advance(float amount, List events) {
                if (engine == null || engine.isPaused()) return;

                List ships = new ArrayList(engine.getShips());
                for (int i = 0; i < ships.size(); i++) {
                    ShipAPI decoy = (ShipAPI) ships.get(i);
                    if (decoy.getOwner() != 1 || !decoy.isAlive() || decoy.isFighter()) continue;
                    if (sprung.contains(decoy)) continue;
                    if (!isDecoy(decoy)) continue;
                    if (decoy.getHullLevel() < DAMAGE_TRIGGER || hasContact(decoy)) {
                        sprung.add(decoy);
                        spring(decoy);
                    }
                }

                for (int i = 0; i < reveals.size(); i++) {
                    Reveal reveal = (Reveal) reveals.get(i);
                    if (reveal.done) continue;
                    reveal.t += amount;
                    float fade = Math.min(1f, reveal.t / REVEAL_FADE);
                    reveal.ship.setJitter(reveal, blastColor, 1f - fade, 3, 0f, 20f * (1f - fade));
                    if (fade >= 1f) reveal.done = true;
                }
            }

            private boolean isDecoy(ShipAPI ship) {
                String hull = ship.getHullSpec().getBaseHullId();
                return "atlas".equals(hull) || "colossus".equals(hull);
            }

            private boolean hasContact(ShipAPI decoy) {
                List ships = engine.getShips();
                for (int i = 0; i < ships.size(); i++) {
                    ShipAPI ship = (ShipAPI) ships.get(i);
                    if (ship.getOwner() != 0 || !ship.isAlive() || ship.isFighter()) continue;
                    float edge = Misc.getDistance(ship.getLocation(), decoy.getLocation())
                            - ship.getCollisionRadius() - decoy.getCollisionRadius();
                    if (edge < CONTACT_RANGE) return true;
                }
                return false;
            }

            private void spring(ShipAPI decoy) {
                // Atlas Q-ships alternate between the two Peregrini cruisers; a Colossus hides an Enforcer.
                String variant;
                if ("colossus".equals(decoy.getHullSpec().getBaseHullId())) {
                    variant = "chief_navigator_enforcer_peregrini_Elite";
                } else {
                    variant = atlasCount++ % 2 == 0
                            ? "chief_navigator_eagle_peregrini_Elite"
                            : "chief_navigator_falcon_peregrini_Elite";
                }
                Vector2f loc = new Vector2f(decoy.getLocation());
                Vector2f vel = new Vector2f(decoy.getVelocity());
                float facing = decoy.getFacing();
                float radius = decoy.getCollisionRadius();
                String name = decoy.getName();

                // The decoy shell blows apart.
                engine.spawnExplosion(loc, vel, blastColor, radius * 2.5f, 1.2f);
                engine.addSmoothParticle(loc, vel, radius * 5f, 1f, 0.05f, 0.5f, Color.white);
                for (int i = 0; i < 14; i++) {
                    Vector2f debrisVel = Misc.getUnitVectorAtDegreeAngle((float) (Math.random() * 360f));
                    debrisVel.scale(100f + (float) Math.random() * 250f);
                    Vector2f.add(debrisVel, vel, debrisVel);
                    engine.addNebulaParticle(loc, debrisVel, radius * (0.5f + (float) Math.random()),
                            2f, 0.1f, 0.3f, 1.5f + (float) Math.random(),
                            new Color(90, 80, 70, 170));
                }
                // Hull plating from the shell, thrown in all directions (vanilla combat debris).
                engine.spawnDebrisSmall(loc, vel, 30, 0f, 360f, 60f, 260f, 720f);
                engine.spawnDebrisMedium(loc, vel, 14, 0f, 360f, 40f, 180f, 360f);
                engine.spawnDebrisLarge(loc, vel, 5, 0f, 360f, 20f, 100f, 180f);
                Global.getSoundPlayer().playSound("explosion_ship", 1f, 1f, loc, vel);
                engine.removeEntity(decoy);

                // The warship inside comes out on the decoy's heading.
                CombatFleetManagerAPI fleet = engine.getFleetManager(FleetSide.ENEMY);
                boolean suppressed = fleet.isSuppressDeploymentMessages();
                fleet.setSuppressDeploymentMessages(true);
                ShipAPI ship = fleet.spawnShipOrWing(variant, loc, facing, 0f);
                fleet.setSuppressDeploymentMessages(suppressed);
                if (ship == null) return;
                ship.getVelocity().set(vel);
                if (name != null && ship.getFleetMember() != null) {
                    ship.getFleetMember().setShipName(name);
                }
                reveals.add(new Reveal(ship));
                engine.addFloatingText(loc, "Q-ship revealed", 28f, textColor, ship, 0f, 0f);
                engine.getCombatUI().addMessage(1, new Object[] {
                        textColor, name != null ? name : "A freighter",
                        Misc.getTextColor(), " was a Q-ship: ",
                        textColor, ship.getHullSpec().getHullName(), Misc.getTextColor(), ". TODO" });
            }
        });
    }

    /** A freshly revealed warship shaking off its decoy shell. */
    private static final class Reveal {
        final ShipAPI ship;
        float t = 0f;
        boolean done = false;

        Reveal(ShipAPI ship) {
            this.ship = ship;
        }
    }
}
