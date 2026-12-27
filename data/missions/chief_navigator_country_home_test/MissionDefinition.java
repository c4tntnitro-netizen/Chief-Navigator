package data.missions.chief_navigator_country_home_test;

import com.fs.starfarer.api.fleet.FleetGoal;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.mission.MissionDefinitionAPI;
import com.fs.starfarer.api.mission.MissionDefinitionPlugin;

/** Mission-only test fight against the Country Home-class drone battlecarrier. */
public final class MissionDefinition implements MissionDefinitionPlugin {
    private static final String DISPLAY_NAME = "Country Home";
    @Override
    public void defineMission(MissionDefinitionAPI api) {
        api.initFleet(FleetSide.PLAYER, "HSS", FleetGoal.ATTACK, false, 5);
        api.initFleet(FleetSide.ENEMY, "", FleetGoal.ATTACK, true, 5);
        api.setFleetTagline(FleetSide.PLAYER, "Capital strike group");
        api.setFleetTagline(FleetSide.ENEMY, DISPLAY_NAME + "-class drone battlecarrier");
        api.addBriefingItem("The " + DISPLAY_NAME + " surrounds itself with a Defense Swarm and sends command swarms at your ships from two launchers. TODO");
        api.addBriefingItem("Command Arc strikes a ship within 3000 units with EMP and knocks it out of phase. Keep your shields facing it. TODO");
        api.addBriefingItem("Its guns cover its wings and forward prongs. Its shield faces forward. TODO");
        api.addToFleet(FleetSide.PLAYER, "onslaught_Standard", FleetMemberType.SHIP, "HSS Resolute", true);
        api.addToFleet(FleetSide.PLAYER, "astral_Elite", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "eagle_Assault", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "chief_navigator_country_home_Assault", FleetMemberType.SHIP, DISPLAY_NAME, true);
        api.initMap(-9000f, 9000f, -9000f, 9000f);
    }
}
