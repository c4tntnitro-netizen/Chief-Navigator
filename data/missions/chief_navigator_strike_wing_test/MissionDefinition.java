package data.missions.chief_navigator_strike_wing_test;

import com.fs.starfarer.api.fleet.FleetGoal;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.mission.MissionDefinitionAPI;
import com.fs.starfarer.api.mission.MissionDefinitionPlugin;

/**
 * Test mission: Task Force Peregrinus's Long-Range Strike Group reinforcing a fight, using the
 * campaign's own strike-group plugin (chiefnavigator.quest.HefStrikeWings). Three Rapid Dragon
 * transports deploy from the enemy's map edge, 4 s apart, with Broadswords, then Longbows, then
 * Tridents, stop while their fighters fly, and retreat off the edge once their fighters are home.
 */
public class MissionDefinition implements MissionDefinitionPlugin {
    static final float FIRST_WAVE_AT = 45f;
    static final int DRAGONS = 3;
    static final float MAP_HALF = 6000f;

    public void defineMission(MissionDefinitionAPI api) {
        api.initFleet(FleetSide.PLAYER, "ISS", FleetGoal.ATTACK, false);
        api.initFleet(FleetSide.ENEMY, "HSS", FleetGoal.ATTACK, true);
        api.setFleetTagline(FleetSide.PLAYER, "Survey escort");
        api.setFleetTagline(FleetSide.ENEMY, "Hegemony patrol");
        api.addBriefingItem("Fight the patrol as normal.");
        api.addBriefingItem("From 45 seconds, up to three Task Force Peregrinus Rapid Dragon transports deploy from the enemy's edge of the map, 4 seconds apart. Each releases two Broadswords, two Longbows and two Tridents at once. TODO");
        api.addBriefingItem("The transports stop 1,500 units inside the edge while their fighters fly. Once the bombers have dropped their payload and the fighters are back, the transports retreat off the edge. TODO");

        api.addToFleet(FleetSide.PLAYER, "eagle_Assault", FleetMemberType.SHIP, "ISS Wayfinder", true);
        api.addToFleet(FleetSide.PLAYER, "falcon_CS", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);

        api.addToFleet(FleetSide.ENEMY, "enforcer_Assault", FleetMemberType.SHIP, true);
        api.addToFleet(FleetSide.ENEMY, "lasher_CS", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "lasher_CS", FleetMemberType.SHIP, false);

        api.initMap(-MAP_HALF, MAP_HALF, -MAP_HALF, MAP_HALF);

        api.addPlugin(chiefnavigator.quest.HefStrikeWings.forMission(
                "Task Force Peregrinus", DRAGONS, FIRST_WAVE_AT));
    }
}
