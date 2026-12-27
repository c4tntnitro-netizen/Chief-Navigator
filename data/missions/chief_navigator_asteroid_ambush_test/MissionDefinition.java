package data.missions.chief_navigator_asteroid_ambush_test;

import chiefnavigator.quest.PeregriniAsteroidAmbush;
import com.fs.starfarer.api.fleet.FleetGoal;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.mission.MissionDefinitionAPI;
import com.fs.starfarer.api.mission.MissionDefinitionPlugin;

public class MissionDefinition implements MissionDefinitionPlugin {
    public void defineMission(MissionDefinitionAPI api) {
        api.initFleet(FleetSide.PLAYER, "ISS", FleetGoal.ATTACK, false);
        api.initFleet(FleetSide.ENEMY, "HSS", FleetGoal.ATTACK, true);
        api.setFleetTagline(FleetSide.PLAYER, "Survey escort");
        api.setFleetTagline(FleetSide.ENEMY, "Task Force Peregrinus");
        api.addBriefingItem("Defeat the Peregrinus patrol in the asteroid belt.");
        api.addBriefingItem("Watch for launch flashes on nearby asteroids. Atropos torpedoes follow the Sabots by two seconds.");
        api.addBriefingItem("Destroy the firing asteroid to stop its torpedoes.");

        api.addToFleet(FleetSide.PLAYER, "eagle_Assault", FleetMemberType.SHIP, "ISS Wayfinder", true);
        api.addToFleet(FleetSide.PLAYER, "falcon_CS", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);

        api.addToFleet(FleetSide.ENEMY, "chief_navigator_eagle_peregrini_Elite", FleetMemberType.SHIP, true);
        api.addToFleet(FleetSide.ENEMY, "chief_navigator_falcon_peregrini_Elite", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "chief_navigator_enforcer_peregrini_Elite", FleetMemberType.SHIP, false);

        api.initMap(-6000f, 6000f, -5200f, 5200f);
        api.addAsteroidField(0f, -600f, 0f, 5600f, 20f, 55f, 120);
        api.addPlugin(PeregriniAsteroidAmbush.forMission());
    }
}
