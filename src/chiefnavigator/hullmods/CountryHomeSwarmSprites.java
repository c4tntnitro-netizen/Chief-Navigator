package chiefnavigator.hullmods;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.ids.HullMods;
import com.fs.starfarer.api.impl.combat.threat.FragmentSwarmHullmod;
import com.fs.starfarer.api.impl.combat.threat.RoilingSwarmEffect;
import com.fs.starfarer.api.impl.combat.threat.RoilingSwarmEffect.RoilingSwarmParams;
import com.fs.starfarer.api.impl.combat.threat.RoilingSwarmEffect.SwarmMember;
import com.fs.starfarer.api.util.Misc;

/**
 * Country Home's Defense Swarm (or Fragment Swarm) draws its pieces from its own steel-and-teal
 * sheet. The swarm itself is the stock one made by FragmentSwarmHullmod; this only
 * changes which 4x4 sheet its members use, and keeps it out of member exchange so
 * its pieces stay on Country Home and other swarms' pieces stay off it.
 */
public final class CountryHomeSwarmSprites extends BaseHullMod {
    public static final String HULLMOD_ID = "chief_navigator_country_home_swarm";
    public static final String SPRITE_CAT = "misc";
    public static final String SPRITE_KEY = "chief_navigator_country_home_fragments";
    private static final String APPLIED_KEY = HULLMOD_ID + "_swarm";

    @Override
    public void advanceInCombat(ShipAPI ship, float amount) {
        if (ship == null || amount <= 0f || Global.getCombatEngine() == null) return;
        if (!ship.getVariant().hasHullMod(DefenseSwarmHullmod.HULLMOD_ID)
                && !ship.getVariant().hasHullMod(HullMods.FRAGMENT_SWARM)) return;

        // Same call the stock hullmod makes; it returns the existing swarm if there is one.
        RoilingSwarmEffect swarm = FragmentSwarmHullmod.createSwarmFor(ship);
        if (swarm == null || ship.getCustomData().get(APPLIED_KEY) == swarm) return;
        ship.setCustomData(APPLIED_KEY, swarm);

        RoilingSwarmParams params = swarm.getParams();
        if (params.memberExchangeClass != null) {
            RoilingSwarmEffect.getExchangeMap().remove(params.memberExchangeClass, swarm);
            params.memberExchangeClass = null;
        }
        params.spriteCat = SPRITE_CAT;
        params.spriteKey = SPRITE_KEY;

        // Members already spawned keep the stock sheet; give them a tile from ours,
        // set up exactly as SwarmMember's constructor does.
        for (SwarmMember member : swarm.getMembers()) {
            SpriteAPI sprite = Global.getSettings().getSprite(SPRITE_CAT, SPRITE_KEY);
            sprite.setTexWidth(0.25f);
            sprite.setTexHeight(0.25f);
            sprite.setTexX(Misc.random.nextInt(4) * 0.25f);
            sprite.setTexY(Misc.random.nextInt(4) * 0.25f);
            sprite.setNormalBlend();
            member.sprite = sprite;
        }
    }
}
