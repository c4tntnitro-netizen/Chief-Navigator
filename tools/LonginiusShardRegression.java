import chiefnavigator.hullmods.LonginiusCore;
import chiefnavigator.systems.OmegaTimeFreezeSystem;
import chiefnavigator.weapons.LonginiusCharge;
import chiefnavigator.weapons.LonginiusImpulse;
import chiefnavigator.weapons.LonginiusShard;
import chiefnavigator.weapons.LonginiusTime;
import com.fs.starfarer.api.*;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.loading.ProjectileSpecAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.api.loading.WeaponSlotAPI;
import com.fs.starfarer.api.plugins.ShipSystemStatsScript.State;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.imageio.ImageIO;
import org.json.JSONObject;
import org.lwjgl.util.vector.Vector2f;

/** Drive the actual weapon callbacks in engine order, without starting a graphical battle. */
public final class LonginiusShardRegression extends WallResearchRegression {
    private static final int CHARGE_TICKS=225; // 10 ms per simulated frame
    private static final int SWEEP_START=CHARGE_TICKS-100;
    private float flux, capacity, charge, cooldown, delay, specDelay;
    private int paid, hits, removed;
    private boolean overloaded, reset, automated, blocked, autofire, powered, selected=true;
    private boolean paused, venting;
    private CombatEntityAPI removedTarget;
    private float facing;
    private final Vector2f muzzle = new Vector2f();
    private final Vector2f center=new Vector2f();
    private final MutableStat time=new MutableStat(1f);
    private final MutableStat world=new MutableStat(1f);
    private final Map<String,Object> data=new HashMap<>();
    private LonginiusCharge windup;
    private CombatLayeredRenderingPlugin sputter;
    private CombatLayeredRenderingPlugin impulse;
    private Object[] hit;
    private final List<ShipAPI> targets = new ArrayList<>();
    private final List<CombatEntityAPI> rocks = new ArrayList<>();
    private final List<CombatEntityAPI> cleared = new ArrayList<>();
    private final List<CombatEntityAPI> destroyed = new ArrayList<>();
    private final LonginiusShard effect = new LonginiusShard();
    private final FluxTrackerAPI tracker = mock(FluxTrackerAPI.class, (n,a)->switch(n) {
        case "getMaxFlux" -> capacity;
        case "getCurrFlux" -> flux;
        case "isOverloaded" -> overloaded;
        case "isOverloadedOrVenting" -> overloaded || venting;
        case "increaseFlux" -> {
            float sum=flux+(float)a[0];
            if ((boolean)a[1] && sum>capacity) overloaded=true;
            flux=Math.min(capacity,sum);
            paid++;
            yield true;
        }
        default -> null;
    });
    private final ShipAIPlugin pilot=mock(ShipAIPlugin.class,(n,a)->null);
    private final ShipHullSpecAPI hull=mock(ShipHullSpecAPI.class,(n,a)->n.equals("getBuiltInMods")
            ? (powered ? List.of(LonginiusCore.ID) : List.of()) : null);
    private final WeaponGroupAPI group=mock(WeaponGroupAPI.class,(n,a)->n.equals("isAutofiring") && autofire);
    private final ShipAPI source=mock(ShipAPI.class,(n,a)->switch(n) {
        case "isAlive" -> true;
        case "getHullSpec" -> hull;
        case "getFluxTracker" -> tracker;
        case "getShipAI" -> automated?pilot:null;
        case "getMutableStats" -> mock(MutableShipStatsAPI.class,(m,b)->m.equals("getTimeMult")?time:null);
        case "getWeaponGroupFor" -> group;
        case "getSelectedGroupAPI" -> selected?group:null;
        default -> null;
    });
    private final ProjectileWeaponSpecAPI spec=mock(ProjectileWeaponSpecAPI.class,(n,a)->switch(n) {
        case "getMaxRange" -> 3000f;
        case "getChargeTime" -> CHARGE_TICKS/100f;
        case "setRefireDelay" -> specDelay=(float)a[0];
        default -> null;
    });
    private final WeaponAPI weapon=mock(WeaponAPI.class,(n,a)->switch(n) {
        case "getSprite", "getGlowSpriteAPI" -> throw new AssertionError("Keep the graded sprites untinted");
        case "getSpec" -> spec;
        case "getShip" -> source;
        case "getCurrAngle" -> facing;
        case "setCurrAngle" -> facing=(float)a[0];
        case "getFirePoint" -> new Vector2f(muzzle);
        case "isFiring" -> charge>0 || cooldown>0;
        case "getChargeLevel" -> charge;
        case "getCooldownRemaining" -> cooldown;
        case "setRemainingCooldownTo" -> cooldown=(float)a[0];
        case "setRefireDelay" -> delay=(float)a[0];
        case "setForceNoFireOneFrame" -> blocked=(boolean)a[0];
        case "forceIdle" -> reset=true;
        default -> null;
    });
    private final CombatEngineAPI engine=mock(CombatEngineAPI.class,(n,a)->switch(n) {
        case "getPlayerShip" -> source;
        case "isEntityInPlay" -> a[0]!=removedTarget && !cleared.contains(a[0]) && !destroyed.contains(a[0]);
        case "isPaused" -> paused;
        case "getViewport" -> Global.getCombatEngine().getViewport();
        case "getTimeMult" -> world;
        case "getCustomData" -> data;
        // In the installed game the UI accessor returns the inverse of CombatState.autopilot.
        case "isUIAutopilotOn" -> !automated;
        case "getShips" -> targets;
        case "getAsteroids" -> rocks;
        case "removeEntity" -> {
            if(a[0] instanceof DamagingProjectileAPI) removed++;
            else cleared.add((CombatEntityAPI)a[0]);
            yield null;
        }
        case "addLayeredRenderingPlugin" -> {
            if(a[0] instanceof LonginiusCharge c) {
                check(windup==null || windup.isExpired(),"Only one active windup");
                windup=c;
                yield null;
            }
            if(!(a[0] instanceof LonginiusImpulse)) {
                check(sputter==null,"Only one overload sputter");
                sputter=(CombatLayeredRenderingPlugin)a[0];
                yield null;
            }
            check(impulse==null,"One impulse per shot");
            impulse=(CombatLayeredRenderingPlugin)a[0];
            var entity=mock(CombatEntityAPI.class,(m,b)->m.equals("getLocation")?center:null);
            impulse.init(entity);
            yield entity;
        }
        case "applyDamage" -> {
            check(!impulse.isExpired() && world.getModifiedValue()==1f,
                    "The impact effects begin at full speed");
            if(a.length==9) {
                var entity=(CombatEntityAPI)a[0];
                check((float)a[2]>=entity.getHitpoints() && a[3]==DamageType.ENERGY &&
                        (boolean)a[5] && a[7]==source && !(boolean)a[8],
                        "Lethal shield-bypassing damage attributed to the shooter");
                destroyed.add(entity);
                yield null;
            }
            hits++; hit=a; yield null;
        }
        default -> null;
    });

    private ShipAPI target(float x, boolean covered) {
        return target(x,covered,3500f,0f);
    }

    private ShipAPI target(float x, boolean covered, float mass, float offset) {
        Vector2f velocity=new Vector2f();
        Vector2f location=new Vector2f(x,offset);
        float[] heading={0};
        float[] spin={0};
        ShieldAPI shield=mock(ShieldAPI.class,(n,a)->switch(n) {
            case "isOn" -> true;
            case "isWithinArc" -> covered;
            case "getLocation" -> location;
            case "getRadius" -> 100f;
            default -> null;
        });
        return mock(ShipAPI.class,(n,a)->switch(n) {
            case "getCollisionClass" -> CollisionClass.SHIP;
            case "isAlive" -> true;
            case "getVelocity" -> velocity;
            case "getLocation" -> location;
            case "getFacing" -> heading[0];
            case "setFacing" -> heading[0]=(float)a[0];
            case "getCollisionRadius" -> 50f;
            case "getMassWithModules" -> mass;
            case "getAngularVelocity" -> spin[0];
            case "setAngularVelocity" -> spin[0]=(float)a[0];
            case "getShield" -> shield;
            case "checkCollisionVsRay" -> com.fs.starfarer.api.util.Misc.intersectSegmentAndCircle(
                    (Vector2f)a[0],(Vector2f)a[1],location,50f);
            default -> null;
        });
    }

    private void begin(float max, float initial) {
        capacity=max; flux=initial;
        // Native weapon.advance consumes the previous frame's forceNoFire flag before charge starts.
        effect.advance(0.01f,engine,weapon);
        effect.advanceAfter(0.01f,engine,weapon);
        check(!blocked,"Trigger available at "+initial+" flux");
        effect.advance(0.01f,engine,weapon);
        charge=1f/CHARGE_TICKS;
        effect.advanceAfter(0.01f,engine,weapon);
    }

    private void fire() {
        int previous=removed;
        float[] baseDamage={20000f};
        var shot=mock(DamagingProjectileAPI.class,(n,a)->switch(n) {
            case "getLocation" -> new Vector2f(muzzle);
            case "getFacing" -> facing;
            case "getProjectileSpec" -> mock(ProjectileSpecAPI.class,(m,b)->m.equals("getImpactMass")?3500f:null);
            case "setDamageAmount" -> baseDamage[0]=(float)a[0];
            case "getDamageAmount" -> baseDamage[0];
            case "getDamageType" -> DamageType.ENERGY;
            default -> null;
        });
        effect.onFire(shot,weapon,engine);
        cooldown=90;
        effect.advanceAfter(0.01f,engine,weapon);
        check(removed==previous+1,"The carrier is removed");
    }

    private void waitForImpact() {
        check(impulse!=null && hits==0,"Silent impulse before impact");
        check(LonginiusCharge.freezeOpacity(engine,0.8f)==0,"Clear center during the cut");
        float base=LonginiusTime.withoutSword(world);
        float shooter=base*LonginiusTime.withoutSword(time);
        float speed=world.getModifiedValue()/base;
        check(Math.abs(speed-0.2f)<0.00001f,"20% speed at release");
        for(int frame=1;frame<=64;frame++) {
            impulse.advance(world.getModifiedValue()/64f);
            float next=world.getModifiedValue()/base;
            check(Math.abs(world.getModifiedValue()*time.getModifiedValue()-shooter)<0.00001f,
                    "Shooter keeps its own clock throughout the cut");
            if(frame<=48)check(Math.abs(next-0.2f)<0.00001f,"Hold 20% speed for 0.75 seconds");
            else check(next>speed && next-speed<0.08f,"Gradual recovery through the final quarter second");
            if(frame==56)check(Math.abs(next-0.6f)<0.00001f,"Halfway through the return");
            if(frame<64)check(hits==0 && LonginiusCharge.freezeOpacity(engine,0.8f)==0,"One second until impact");
            speed=next;
        }
        check(Math.abs(speed-1f)<0.00001f,"Full speed after one second");
        check(LonginiusCharge.freezeOpacity(engine,0.8f)==0.8f,"Original system tint restored at impact");
    }

    private void checkSputter() throws Exception {
        check(sputter!=null && !sputter.isExpired() && impulse==null && hits==0 && delay==0,
                "An overload leaves only the muzzle light");
        var level=sputter.getClass().getDeclaredMethod("brightness");
        level.setAccessible(true);
        paused=true;
        sputter.advance(1f);
        paused=false;
        int peaks=0, brightFrames=0, darkFrames=0;
        float peak=0, lastPeak=Float.POSITIVE_INFINITY;
        for(int i=0;i<=90;i++) {
            float value=(float)level.invoke(sputter);
            if(value>=0.75f)brightFrames++;
            if(value<0.001f)darkFrames++;
            if(value>0.01f && peak<=0.01f && peaks>0) {
                check(darkFrames>=8,"Each relight follows a visible dark gap");
                darkFrames=0;
            }
            peak=Math.max(peak,value);
            if(value<0.001f && peak>0.01f) {
                peaks++;
                check(peak<lastPeak && brightFrames>=8,"Each flicker has a sustained bright core");
                lastPeak=peak;
                brightFrames=0;
                peak=0;
            }
            sputter.advance(0.01f);
        }
        check(peaks==3 && peak<0.001f && sputter.isExpired(),"Muzzle sputters out in 0.90 seconds");
    }

    private void alternatingSounds() {
        var clips=new ArrayList<String>();
        String slow="chief_navigator_omega_time_freeze";
        Global.setSoundPlayer(mock(SoundPlayerAPI.class,(n,a)->{
            if(n.equals("playUISound")) {
                check(slow.equals(a[0]) && (float)a[1]==1f && (float)a[2]==0.5f,"Sword slowdown at half volume");
                clips.add((String)a[0]);
            } else if(n.equals("playSound")) {
                check((float)a[1]==1f && (float)a[2]==1f,"Keep the railgun clips at their configured levels");
                check(((Vector2f)a[3]).lengthSquared()==0,"Railgun audio originates at the muzzle");
                clips.add((String)a[0]);
            }
            return null;
        }));
        for(float residual:new float[]{0,1,0,0,0}) {
            charge=cooldown=0;
            overloaded=false;
            impulse=null;
            int before=clips.size();
            begin(15000,residual);
            check(clips.size()==before,"No sound on trigger or overload");
            if(residual==0) {
                for(int i=2;i<CHARGE_TICKS;i++) {
                    effect.advance(.01f,engine,weapon);
                    charge=(float)i/CHARGE_TICKS;
                    effect.advanceAfter(.01f,engine,weapon);
                    check(clips.size()==before+(i>=SWEEP_START?1:0),"One time cue when the last second starts");
                }
            }
            fire();
            check(clips.size()==before+(residual==0?1:0),"Release does not repeat the time cue");
            if(residual==0) {
                waitForImpact();
                impulse.cleanup();
            }
            check(clips.size()==before+(residual==0?2:0),"One time cue and one impact per shot");
        }
        String a=LonginiusShard.ID+"_fire_a", b=LonginiusShard.ID+"_fire_b";
        check(clips.equals(List.of(slow,a,slow,b,slow,a,slow,b)),"A misfire preserves the next railgun clip");
    }

    private void facet(float max, float initial, float expectedDamage) {
        powered=true;
        automated=true;
        targets.add(target(1000,false));
        begin(max,initial);
        check(paid==0 && flux==initial && !overloaded && !reset,"Core bypasses flux on charge");
        for(int i=2;i<CHARGE_TICKS;i++) {
            effect.advance(0.01f,engine,weapon);
            charge=(float)i/CHARGE_TICKS;
            effect.advanceAfter(0.01f,engine,weapon);
        }
        check(windup!=null && hits==0,"Facet still charges before firing");
        fire();
        waitForImpact();
        check(hits==1 && paid==0 && flux==initial && !overloaded,"Flux-free Left Hand Sword release at "+initial);
        check(Math.abs((float)hit[3]-expectedDamage)<0.01f,"Ish scales with capacity even when the core pays the cost");
        check(delay==25.5f && delay+spec.getChargeTime()==27.75f && specDelay==delay,
                "Ish keeps its 25.5-second recharge after the shorter charge");
    }

    private void shot(float max, float seconds, float expectedDamage, boolean shield) {
        targets.add(target(2400,false));
        var near=target(1100,shield);
        targets.add(near);
        begin(max,0);
        check(flux==capacity && !overloaded && !reset,"Exactly full on first charge frame");
        check(windup!=null && !windup.isExpired() && world.getModifiedValue()==1f && time.getModifiedValue()==1f,
                "Muzzle glow begins with payment, before the slowdown");
        float previousSpeed=1f;
        for(int i=2;i<=CHARGE_TICKS;i++){
            effect.advance(0.01f,engine,weapon);
            charge=(float)i/CHARGE_TICKS;
            if(i<CHARGE_TICKS)effect.advanceAfter(0.01f,engine,weapon);
            if(windup!=null)windup.advance(0.01f);
            float speed=world.getModifiedValue();
            if(i<=SWEEP_START)check(speed==1f,"Normal speed for the first 1.25 seconds");
            if(i>SWEEP_START && i<CHARGE_TICKS)check(speed<previousSpeed && previousSpeed-speed<0.013f && speed>=0.2f,
                    "Ease into the slowdown during the laser sweep");
            if(i==SWEEP_START+50)check(Math.abs(speed-0.6f)<0.00001f,"60% speed halfway through the sweep");
            check(Math.abs(speed*time.getModifiedValue()-1f)<0.00001f,"Shooter keeps normal speed");
            previousSpeed=speed;
        }
        check(paid==1 && hits==0 && !overloaded && impulse==null,"Single payment before release");
        check(LonginiusCharge.freezeOpacity(engine,0.8f)==0,"Charge replaces the freeze tint at release");
        fire();
        check(Math.abs(previousSpeed-world.getModifiedValue())<0.001f,"Smooth transition from sweep to cut");
        waitForImpact();
        check(windup.isExpired() && world.getModifiedValue()==1 && time.getModifiedValue()==1
                && data.isEmpty(),"Impact clears the windup and restores time");
        check(hits==1 && hit[1]==near && Math.abs(((Vector2f)hit[2]).x-(shield?1000:1050))<0.1f,
                "Nearest shield or hull");
        check(Math.abs((float)hit[3]-expectedDamage)<0.01f,
                "Expected "+expectedDamage+" damage at "+max+" flux capacity, got "+hit[3]);
        check(hit[4]==DamageType.ENERGY && (boolean)hit[6]!=shield && hit[8]==source,
                "Damage type, shield handling and attribution");
        check(Math.abs(near.getVelocity().x-112.5f)<0.01f && near.getVelocity().y==0
                && near.getAngularVelocity()==0 && targets.get(0).getVelocity().lengthSquared()==0,
                "Centered shield or hull hit transfers the ram once to the first body");
        check(delay==seconds && specDelay==seconds,"Tracker and HUD recharge at "+max);
        check(impulse!=null && Math.abs(center.x-1500f)<0.1f && center.y==0
                && impulse.getRenderRadius()>=center.x,"Cut follows the full firing line");
        check(impulse.getActiveLayers().contains(CombatEngineLayers.JUST_BELOW_WIDGETS),
                "Impulse visible over combat scene");
        check(!impulse.isExpired(),"The impact flash begins with the hit");
        impulse.cleanup();
        check(impulse.isExpired(),"Cleanup ends the flare");
        effect.advance(0.01f,engine,weapon);
        effect.advanceAfter(0.01f,engine,weapon);
        check(paid==1 && hits==1,"Cooldown is not a second charge");
    }

    private static void ramming() {
        var glancing=new LonginiusShardRegression();
        var target=glancing.target(550,false,3500,25);
        glancing.targets.add(target);
        glancing.begin(15000,0);
        glancing.fire();
        glancing.waitForImpact();
        check(Math.abs(target.getVelocity().x-75)<0.01f &&
                Math.abs(target.getAngularVelocity()-Math.toDegrees(3))<0.01f,"Off-axis impact transfers torque");

        var light=new LonginiusShardRegression();
        target=light.target(550,false,700,0);
        target.getVelocity().set(-15f,40f);
        light.targets.add(target);
        light.begin(15000,0);
        light.fire();
        light.waitForImpact();
        check(Math.abs(target.getVelocity().x-185f)<0.01f && target.getVelocity().y==40f,
                "Light ship recoils farther and keeps transverse motion");

        var fleeing=new LonginiusShardRegression();
        target=fleeing.target(550,false);
        target.getVelocity().set(300,0);
        fleeing.targets.add(target);
        fleeing.begin(15000,0);
        fleeing.fire();
        fleeing.waitForImpact();
        check(target.getVelocity().x==300 && fleeing.hits==1,"Hitscan cannot pull a fleeing target backward");
    }

    private static void delay() {
        var f=new LonginiusShardRegression();
        var target=f.target(700,false);
        var intercept=f.target(900,true);
        intercept.getLocation().set(900f,450f);
        f.targets.add(target);
        f.targets.add(intercept);
        var sounds=new ArrayList<String>();
        Global.setSoundPlayer(mock(SoundPlayerAPI.class,(n,a)->{
            if(n.equals("playSound")) {
                check(f.hits==1 && intercept.getVelocity().x>0,"Damage and knockback precede audio");
                check(((Vector2f)a[3]).equals(f.muzzle),"Report follows the firing mount");
                sounds.add((String)a[0]);
            }
            return null;
        }));
        f.begin(20000,0);
        f.fire();
        f.paused=true;
        f.impulse.advance(5f*f.world.getModifiedValue());
        f.paused=false;
        f.impulse.advance(0.99f*f.world.getModifiedValue());
        check(target.getVelocity().lengthSquared()==0 && f.hits==0 && sounds.isEmpty(),
                "Manual pause does not consume the hold, damage and sound wait");
        f.muzzle.set(100f,200f);
        f.facing=90f; // Turret movement cannot steer the line.
        intercept.getLocation().set(900f,200f);
        f.impulse.advance(0.01f*f.world.getModifiedValue());
        check(f.hit[1]==intercept && sounds.size()==1 && target.getVelocity().lengthSquared()==0,
                "The ship on the moving line at impact takes the hit");
        check(Vector2f.sub((Vector2f)f.hit[2],new Vector2f(800f,200f),null).length()<0.001f
                && !(boolean)f.hit[6] && f.center.equals(new Vector2f(1600f,200f)),
                "Shield contact and cut follow the muzzle even without render callbacks");
        f.impulse.advance(0.6f);
        f.impulse.cleanup();
        check(f.hits==1 && sounds.size()==1 && f.world.getModifiedValue()==1,"Impact exactly once");
        Global.setSoundPlayer(mock(SoundPlayerAPI.class,(n,a)->null));

        var concurrent=new LonginiusShardRegression();
        concurrent.begin(15000,0);
        concurrent.fire();
        var first=concurrent.impulse;
        float speed=concurrent.world.getModifiedValue();
        concurrent.impulse=null;
        concurrent.charge=concurrent.cooldown=0;
        concurrent.begin(15000,0);
        concurrent.charge=0.8f;
        concurrent.effect.advanceAfter(0.01f,concurrent.engine,concurrent.weapon);
        check(concurrent.world.getModifiedValue()==0.2f && concurrent.time.getModifiedValue()==5f,
                "A charging mount shares the existing cut's slowdown");
        concurrent.fire();
        check(concurrent.world.getModifiedValue()==speed && concurrent.time.getModifiedValue()==5f,
                "Overlapping cuts share one slowdown and one shooter correction");
        first.advance(speed);
        first.cleanup();
        check(concurrent.world.getModifiedValue()==speed && concurrent.time.getModifiedValue()==5f,
                "One release leaves the other hold intact");
        concurrent.impulse.cleanup();
        check(concurrent.world.getModifiedValue()==1 && concurrent.time.getModifiedValue()==1 && concurrent.data.isEmpty(),
                "Early cleanup restores the clock");

        var gone=new LonginiusShardRegression();
        gone.targets.add(target);
        gone.begin(15000,0);
        gone.fire();
        gone.removedTarget=target;
        gone.waitForImpact();
        check(gone.hits==0,"Skip a target removed during the hold");

        var dodge=new LonginiusShardRegression();
        var escaping=dodge.target(650,false);
        dodge.targets.add(escaping);
        dodge.begin(15000,0);
        dodge.fire();
        escaping.getLocation().y=300f;
        dodge.waitForImpact();
        check(dodge.hits==0,"Ships can leave the cut before damage");
    }

    private CombatEntityAPI rock(float x, float y) {
        var rock=mock(CombatEntityAPI.class,(n,a)->switch(n) {
            case "getCollisionClass" -> CollisionClass.ASTEROID;
            case "getLocation" -> new Vector2f(x,y);
            case "getCollisionRadius" -> 20f;
            case "getHitpoints" -> 40000f;
            default -> null;
        });
        rocks.add(rock);
        return rock;
    }

    private ShipAPI obstacle(String kind, float x, float y) {
        var center=new Vector2f(x,y);
        boolean fighter=kind.equals("fighter") || kind.equals("shielded");
        ShieldAPI shield=kind.equals("shielded") ? mock(ShieldAPI.class,(n,a)->switch(n) {
            case "isOn", "isWithinArc" -> true;
            case "getLocation" -> center;
            case "getRadius" -> 40f;
            default -> null;
        }) : null;
        var outline=mock(BoundsAPI.class,(n,a)->null);
        var obstacle=mock(ShipAPI.class,(n,a)->switch(n) {
            case "isFighter","isAlive" -> fighter;
            case "isPiece" -> kind.equals("piece");
            case "isHulk" -> !fighter;
            case "getShield" -> shield;
            case "getLocation" -> center;
            case "getHitpoints" -> fighter ? 1500f : 0f;
            case "getCollisionClass" -> fighter ? CollisionClass.FIGHTER : CollisionClass.SHIP;
            case "getCollisionRadius" -> 25f;
            case "getExactBounds" -> kind.equals("piece") ? null : outline;
            case "checkCollisionVsRay" -> com.fs.starfarer.api.util.Misc.intersectSegmentAndCircle(
                    (Vector2f)a[0],(Vector2f)a[1],center,10f);
            case "setHulkChanceOverride" -> {
                check(fighter && (float)a[0]==0f,"Fighters leave no hulk");
                yield null;
            }
            default -> null;
        });
        targets.add(obstacle);
        return obstacle;
    }

    private static void penetration() {
        var shot=new LonginiusShardRegression();
        var rock=shot.rock(200,0);
        var hulk=shot.obstacle("hulk",300,0);
        var piece=shot.obstacle("piece",360,0);
        var first=shot.obstacle("fighter",400,0);
        var second=shot.obstacle("fighter",450,80);
        var shielded=shot.obstacle("shielded",480,35);
        shot.obstacle("fighter",500,15); // Within its collision radius but outside its outline.
        shot.obstacle("hulk",550,15);
        shot.rock(620,25);
        shot.obstacle("fighter",760,0);
        shot.obstacle("piece",960,0);
        shot.rock(740,0);
        shot.begin(17000,0);
        shot.fire();
        check(shot.destroyed.isEmpty() && shot.cleared.isEmpty(),"No early losses during the cut");
        second.getLocation().y=0f;
        var blocker=shot.target(800,true); // The shield intercepts at x=700.
        shot.targets.add(blocker);
        shot.waitForImpact();
        check(shot.cleared.equals(List.of(hulk,piece)),"Only intersected wreckage ahead of the shield is erased");
        check(shot.destroyed.size()==4 && shot.destroyed.containsAll(List.of(first,second,shielded,rock)),
                "Every fighter and asteroid on the live segment is destroyed exactly once");
        check(shot.hits==1 && shot.hit[1]==blocker && !(boolean)shot.hit[6] && blocker.getVelocity().x>0f &&
                Math.abs((float)shot.hit[3]-17500f)<0.01f,
                "The first shield receives full damage and momentum");

        var miss=new LonginiusShardRegression();
        miss.rock(-40,0);
        var last=miss.rock(3010,0);
        miss.obstacle("fighter",3030,0);
        var scrap=miss.obstacle("piece",2700,0);
        miss.removedTarget=miss.obstacle("fighter",2400,0);
        miss.begin(15000,0);
        miss.fire();
        miss.waitForImpact();
        check(miss.hits==0 && miss.destroyed.equals(List.of(last)) && miss.cleared.equals(List.of(scrap)),
                "A miss clears only the forward 3000-unit segment, including the edge of a rock");
    }

    private static void armorPlate(float hp, boolean attached, boolean stopsShot) {
        var shot=new LonginiusShardRegression();
        var parent=shot.target(800,false);
        var slot=mock(WeaponSlotAPI.class,(n,a)->null);
        var center=new Vector2f(700,0);
        // Knights of Ludd's Alysse hides intact armor from the AI by marking it as a hulk.
        var plate=mock(ShipAPI.class,(n,a)->switch(n) {
            case "getParentStation" -> parent; // May persist even after detachment.
            case "getStationSlot" -> attached ? slot : null;
            case "isHulk" -> true;
            case "isAlive" -> false;
            case "getHitpoints" -> hp;
            case "getCollisionClass" -> CollisionClass.SHIP;
            case "getLocation" -> center;
            case "getCollisionRadius" -> 80f;
            case "checkCollisionVsRay" -> com.fs.starfarer.api.util.Misc.intersectSegmentAndCircle(
                    (Vector2f)a[0],(Vector2f)a[1],center,45f);
            default -> null;
        });
        shot.targets.add(parent);
        shot.targets.add(plate);
        shot.begin(15000,0);
        shot.fire();
        shot.waitForImpact();
        check(shot.hits==1 && shot.hit[1]==(stopsShot ? plate : parent),
                "Alysse armor interception at "+hp+" HP, attached="+attached);
        check(shot.cleared.contains(plate)==!attached,"Only the loose armor plate is debris");
        check(parent.getVelocity().x>0f,"The carrier receives momentum from the hit");
    }

    private static void freeze() {
        var data=new HashMap<String,Object>();
        var shot=new LonginiusShardRegression();
        var world=shot.world;
        var local=new MutableStat(1);
        var shell=new MutableStat(1);
        var sword=new LonginiusShardRegression();
        sword.cooldown=LonginiusCore.COOLDOWN;
        var mounts=new ArrayList<WeaponAPI>();
        mounts.add(sword.weapon);
        float[] cooldowns={14f,8f,2f,1f,.05f,.5f,2f,0f};
        for (int i=0;i<cooldowns.length;i++) {
            int slot=i;
            mounts.add(mock(WeaponAPI.class,(n,a)->switch(n) {
                case "getCooldownRemaining" -> cooldowns[slot];
                case "setRemainingCooldownTo" -> {
                    check(cooldowns[slot]>0f,"Leave ready or charging weapons alone");
                    yield cooldowns[slot]=(float)a[0];
                }
                default -> throw new AssertionError("Unexpected weapon change "+n);
            }));
        }
        ShipAPI[] facet=new ShipAPI[1];
        var stats=mock(MutableShipStatsAPI.class,(n,a)->switch(n) {
            case "getEntity" -> facet[0];
            case "getTimeMult" -> local;
            default -> throw new AssertionError("Unexpected Facet stat "+n);
        });
        facet[0]=mock(ShipAPI.class,(n,a)->switch(n){
            case "getCustomData" -> data;
            case "setCustomData" -> data.put((String)a[0],a[1]);
            case "removeCustomData" -> data.remove(a[0]);
            case "isAlive" -> true;
            case "getMutableStats" -> stats;
            case "getAllWeapons" -> mounts;
            case "giveCommand","setShipTarget","setShipAI" -> throw new AssertionError("Movement override");
            default -> null;
        });
        var active=new boolean[1];
        var player=mock(ShipAPI.class,(n,a)->switch(n){
            case "isAlive" -> true;
            case "getSystem" -> mock(ShipSystemAPI.class,(m,b)->switch(m){
                case "getId" -> "temporalshell";
                case "isActive" -> active[0];
                default -> null;
            });
            case "getMutableStats" -> mock(MutableShipStatsAPI.class,(m,b)->m.equals("getTimeMult")?shell:null);
            default -> null;
        });
        CombatLayeredRenderingPlugin[] layer=new CombatLayeredRenderingPlugin[1];
        var freezeVolumes=new ArrayList<Float>();
        Global.setSoundPlayer(mock(SoundPlayerAPI.class,(n,a)->{
            if(n.equals("playUISound") && "chief_navigator_omega_time_freeze".equals(a[0])) {
                check((float)a[1]==1f,"Keep the Facet's original pitch");
                freezeVolumes.add((float)a[2]);
            }
            return null;
        }));
        Global.setCombatEngine(mock(CombatEngineAPI.class,(n,a)->switch(n){
            case "getPlayerShip" -> player;
            case "getShips" -> List.of(facet[0],player);
            case "getTimeMult" -> world;
            case "addLayeredRenderingPlugin" -> { layer[0]=(CombatLayeredRenderingPlugin)a[0]; yield null; }
            default -> null;
        }));
        var stop=new OmegaTimeFreezeSystem();
        stop.apply(stats,"freeze",State.IN,0.5f);
        check(world.getModifiedValue()==1 && sword.cooldown==LonginiusCore.COOLDOWN
                && cooldowns[0]==14f,"No freeze or weapon refresh during charge");
        stop.apply(stats,"freeze",State.ACTIVE,1);
        check(freezeVolumes.equals(List.of(0.5f)),"Facet slowdown plays once at half volume");
        check(sword.cooldown==0f && Arrays.equals(cooldowns,new float[8]),"Refresh all of Ish's mounts");
        sword.cooldown=LonginiusCore.COOLDOWN;
        cooldowns[7]=.5f;
        check(world.getModifiedValue()==0.01f && shell.getModifiedValue()==1
                && world.getModifiedValue()*local.getModifiedValue()==1f,"Facet moves at normal speed");
        active[0]=true;
        stop.apply(stats,"freeze",State.ACTIVE,1);
        check(world.getModifiedValue()*shell.getModifiedValue()==1f,"Temporal Shell counters");
        shot.begin(15000,0);
        shot.fire();
        stop.apply(stats,"freeze",State.ACTIVE,1);
        check(Math.abs(world.getModifiedValue()*local.getModifiedValue()-0.2f)<0.00001f
                && Math.abs(world.getModifiedValue()*shell.getModifiedValue()-0.2f)<0.00001f,
                "The Sword slows the non-firing Facet and Temporal Shell to 20% of their own rates");
        shot.waitForImpact();
        check(Math.abs(world.getModifiedValue()*local.getModifiedValue()-1f)<0.00001f
                && Math.abs(world.getModifiedValue()*shell.getModifiedValue()-1f)<0.00001f,
                "System clock and Temporal Shell restored");
        stop.apply(stats,"freeze",State.OUT,0.8f);
        check(sword.cooldown==LonginiusCore.COOLDOWN && cooldowns[7]==.5f && shot.cooldown>0,
                "One refresh per activation, only on Ish");
        check(world.getModifiedValue()==1 && shell.getModifiedValue()==1 && local.getModifiedValue()==1,
                "Release at end of active phase");
        stop.unapply(stats,"freeze");
        stop.apply(stats,"freeze",State.ACTIVE,1);
        check(sword.cooldown==0f && cooldowns[7]==0f,"Refresh again on the next activation");
        layer[0].cleanup();
        check(world.getModifiedValue()==1 && shell.getModifiedValue()==1,"Release on removal mid-freeze");
    }

    private static void lockedAim(boolean powered) throws Exception {
        var f=new LonginiusShardRegression();
        f.powered=powered;
        f.capacity=15000;
        f.facing=90;
        f.effect.advance(0.01f,f.engine,f.weapon);
        f.facing=91; // native turning on the trigger frame
        f.charge=1f/CHARGE_TICKS;
        f.effect.advanceAfter(0.01f,f.engine,f.weapon);
        check(f.facing==90,"Lock the bearing on trigger press");
        for(float charge:new float[]{0.3f,0.7f,0.9f}) {
            f.facing=110; // ship rotation
            f.effect.advance(0.01f,f.engine,f.weapon);
            check(f.facing==90,"Restore the bearing before the native firing step");
            f.facing=75; // cursor or arc adjustment
            f.charge=charge;
            f.effect.advanceAfter(0.01f,f.engine,f.weapon);
            check(f.facing==90,"Keep the barrel on the original bearing");
        }
        f.muzzle.set(72,23);
        f.facing=15; // even a different carrier angle cannot steer the actual ray
        f.fire();
        check(Math.abs(f.center.x-72)<0.01f && Math.abs(f.center.y-1523)<0.01f,
                "Use the live muzzle and the original angle");
        f.waitForImpact();
        f.facing=180;
        f.effect.advance(0.01f,f.engine,f.weapon);
        check(f.facing==180,"Release the aim lock after firing");
    }

    private static void lance() throws Exception {
        var view=mock(ViewportAPI.class,(n,a)->switch(n) {
            case "getVisibleWidth" -> 8000f;
            case "getVisibleHeight" -> 4500f;
            case "getLLX" -> -3000f;
            case "getLLY" -> -4000f;
            case "convertScreenWidthToWorldWidth" -> (float)a[0]*3.125f;
            default -> null;
        });
        var reach=LonginiusCharge.class.getDeclaredMethod("sweepReach",ViewportAPI.class,
                float.class,float.class,float.class,float.class);
        reach.setAccessible(true);
        var growth=LonginiusCharge.class.getDeclaredMethod("lanceGrowth",float.class);
        growth.setAccessible(true);
        for(float angle:new float[]{0,23,90,135,180,270}) {
            double radians=Math.toRadians(angle);
            float span=(float)reach.invoke(null,view,0f,0f,angle,0.16f);
            for(float x:new float[]{-3000,5000}) for(float y:new float[]{-4000,500}) {
                check(Math.abs(x*Math.cos(radians)+y*Math.sin(radians))<span,"Sweep covers the far edge at "+angle);
            }
            check((float)reach.invoke(null,view,0f,0f,angle,0.08f)==span*0.5f
                    && (float)reach.invoke(null,view,0f,0f,angle,1f)==span,"Reach both ways before widening");
        }
        float previous=0;
        for(int frame=0;frame<=100;frame++) {
            float width=(float)growth.invoke(null,frame/100f);
            check(width>=previous && width<=1f,"The lance widens continuously");
            if(frame<=16)check(width==0,"Thin white sweep");
            if(frame>=85)check(width==1,"Hold the white cut's width through release");
            previous=width;
        }
    }

    private static void impulseWave() throws Exception {
        var push = LonginiusImpulse.class.getDeclaredMethod("wavePush", float.class, float.class);
        push.setAccessible(true);
        float previousFront = 0f;
        for (int frame = 0; frame <= 30; frame++) {
            float progress = frame / 30f;
            float peak = 0f, front = 0f, last = -1f;
            for (int sample = 0; sample <= 1200; sample++) {
                float distance = sample / 1000f;
                float shift = (float)push.invoke(null, distance, progress);
                check(shift >= 0f && distance + shift > last, "Outward motion without texture folds");
                last = distance + shift;
                if (sample == 0 || frame == 0 || frame == 30) check(shift == 0f, "Seam and endpoints stay pinned");
                if (shift > peak) { peak = shift; front = distance; }
            }
            if (frame > 0 && frame < 30) {
                check(peak > 0f && front > previousFront, "Wave travels away from the white line");
                previousFront = front;
            }
        }
    }

    private static void slice() throws Exception {
        var f=new LonginiusShardRegression();
        f.begin(15000,0);
        f.fire();
        for(int frame=0;frame<60;frame++) {
            check(!f.impulse.isExpired() && f.hits==0,"Hold the cut until damage");
            f.impulse.advance(f.world.getModifiedValue()/60f);
        }
        check(!f.impulse.isExpired() && f.data.isEmpty() && f.world.getModifiedValue()==1f,
                "Full speed before the impact effects");
        f.paused=true;
        f.impulse.advance(1f);
        f.paused=false;
        f.impulse.advance(0.05f);
        var offset=LonginiusImpulse.class.getDeclaredMethod("splitOffset");
        offset.setAccessible(true);
        var lineScale=LonginiusImpulse.class.getDeclaredMethod("lineScale");
        lineScale.setAccessible(true);
        float previous=(float)offset.invoke(f.impulse);
        float width=(float)lineScale.invoke(f.impulse);
        check(Math.abs(width-4.5f)<0.00001f,"Keep the full impact width");
        check(Math.abs(previous-0.02f)<0.000001f,"The flash reveals a 2% offset per side after manual pause");
        for(int frame=1;frame<=90;frame++) {
            check(!f.impulse.isExpired(),"Keep the white seam through the return");
            f.impulse.advance(1f/120f);
            float current=(float)offset.invoke(f.impulse);
            check(current<previous && current>=0f,"Both halves move steadily toward alignment");
            float nextWidth=(float)lineScale.invoke(f.impulse);
            check(nextWidth<width && nextWidth>=0.99999f,"The white line keeps narrowing after the impact flare");
            width=nextWidth;
            if(frame==45)check(Math.abs(current-0.01f)<0.000001f,"Halfway aligned after 375 ms");
            if(frame==1 || frame==90)check(previous-current<0.00001f,"Ease into and out of the motion");
            previous=current;
        }
        check(previous<0.000001f && !f.impulse.isExpired() && f.world.getModifiedValue()==1f,
                "Scene aligned with the line still visible after 750 ms");
        check(Math.abs(width-1f)<0.00001f,"The white seam reaches its base width at alignment");
        for(int frame=1;frame<=30;frame++) {
            check(!f.impulse.isExpired(),"The taper lasts a full quarter second");
            f.impulse.advance(1f/120f);
            float current=(float)lineScale.invoke(f.impulse);
            check(current<width && current>=0f,"The white line shrinks steadily");
            check((float)offset.invoke(f.impulse)==0f && f.world.getModifiedValue()==1f,
                    "The taper leaves the screen aligned at normal speed");
            if(frame==15)check(Math.abs(current-0.375f)<0.0001f,"The final taper eases to a stop");
            width=current;
        }
        check(width<0.000001f && f.impulse.isExpired(),"The white line closes completely after 250 ms");
    }

    private static void mountArt(String mount) throws Exception {
        var spec=new JSONObject(Files.readString(Path.of("data/weapons",LonginiusShard.ID+".wpn")));
        var core=Path.of("").toAbsolutePath();
        while(core!=null && !Files.isDirectory(core.resolve("starsector-core"))) core=core.getParent();
        check(core!=null,"Find the installed game for the Rift Cascade Emitter comparison");
        core=core.resolve("starsector-core");
        var emitter=new JSONObject(Files.readString(core.resolve("data/weapons/riftcascade.wpn"))
                .replaceAll("(?m)^[ \\t]*#.*$", ""));
        var original=ImageIO.read(core.resolve(emitter.getString(mount+"Sprite")).toFile());
        var base=ImageIO.read(Path.of(spec.getString(mount+"Sprite")).toFile());
        check(base.getWidth()==original.getWidth() && base.getHeight()==original.getHeight(),
                mount+" keeps the emitter dimensions");
        for(String key:List.of("GlowSprite","Offsets","AngleOffsets")) {
            check(spec.get(mount+key).toString().equals(emitter.get(mount+key).toString()),mount+" original "+key);
        }
        long before=0,after=0;
        for(int y=0;y<base.getHeight();y++)for(int x=0;x<base.getWidth();x++) {
            int a=original.getRGB(x,y), b=base.getRGB(x,y);
            check((a>>>24)==(b>>>24),mount+" original silhouette");
            if((a>>>24)<128)continue;
            before+=(a>>16&255)+(a>>8&255)+(a&255);
            after+=(b>>16&255)+(b>>8&255)+(b&255);
        }
        check(after<before && after>before*0.8,mount+" subtle darkening");
    }

    public static void main(String[] args) throws Exception {
        mountArt("turret");
        mountArt("hardpoint");
        Global.setSettings(mock(SettingsAPI.class,(n,a)->n.equals("getModManager")
                ?mock(ModManagerAPI.class,(m,b)->null):null));
        new LonginiusShardRegression().alternatingSounds();
        Global.setSoundPlayer(mock(SoundPlayerAPI.class,(n,a)->null));
        lockedAim(false);
        lockedAim(true);
        lance();
        impulseWave();
        slice();
        new LonginiusShardRegression().facet(12600,0,12339.70f);
        new LonginiusShardRegression().facet(25000,24500,20000);
        new LonginiusShardRegression().facet(20000,20000,18553.51f);
        var busy=new LonginiusShardRegression();
        busy.powered=true;
        busy.overloaded=true;
        busy.begin(15000,15000);
        check(busy.reset && busy.paid==0,"Core respects overload and venting");
        new LonginiusShardRegression().shot(750,1800000f/5750f,951.57f,false); // Mudskipper Mk.II
        new LonginiusShardRegression().shot(5500,1800000f/10500f,5849.625f,false);
        new LonginiusShardRegression().shot(11000,112.5f,10000,true); // Eagle
        new LonginiusShardRegression().shot(15000,90,15343.59f,true);
        new LonginiusShardRegression().shot(17000,1800000f/22000f,17500,false); // Onslaught
        new LonginiusShardRegression().shot(20000,72,18553.51f,false);
        new LonginiusShardRegression().shot(25000,60,20000,false); // Paragon
        new LonginiusShardRegression().shot(33000,1800000f/38000f,21799.71f,true);
        for(float residual:new float[]{Float.MIN_VALUE,0.1f,1f,14000f,15000f}) {
            var f=new LonginiusShardRegression();
            f.begin(15000,residual);
            check(f.overloaded && f.reset && f.paid==1,"Overload for residual "+residual);
            f.fire();
            check(f.hits==0 && f.delay==0 && f.impulse==null && f.windup==null,
                    "Failed trigger cancels damage, windup, impulse and recharge");
            f.checkSputter();
            check(f.world.getModifiedValue()==1f && f.time.getModifiedValue()==1f && f.data.isEmpty(),
                    "Failed trigger leaves time alone");
        }
        var early=new LonginiusShardRegression();
        early.begin(15000,0);
        early.charge=0;
        early.effect.advance(0.01f,early.engine,early.weapon);
        check(early.windup.isExpired() && early.sputter==null && early.data.isEmpty() && early.world.getModifiedValue()==1f
                && early.time.getModifiedValue()==1f,"Interrupting the early glow clears it without changing time");
        var vent=new LonginiusShardRegression();
        vent.begin(15000,0);
        vent.venting=true;
        vent.windup.advance(0.01f);
        check(vent.windup.isExpired() && vent.sputter==null,"Venting is not an overload");
        var earlyOverload=new LonginiusShardRegression();
        earlyOverload.begin(15000,0);
        earlyOverload.overloaded=true;
        earlyOverload.charge=0;
        earlyOverload.effect.advance(0.01f,earlyOverload.engine,earlyOverload.weapon);
        earlyOverload.windup.advance(0.01f);
        earlyOverload.checkSputter();
        var aborted=new LonginiusShardRegression();
        aborted.world.modifyMult("freeze",0.01f);
        aborted.time.modifyMult("freeze",100f);
        aborted.begin(15000,0);
        aborted.charge=0.85f;
        aborted.effect.advanceAfter(0.01f,aborted.engine,aborted.weapon);
        check(Math.abs(aborted.world.getModifiedValue()*aborted.time.getModifiedValue()-1f)<0.00001f,
                "Time Freeze keeps normal Facet speed");
        aborted.overloaded=true;
        aborted.windup.advance(0.01f);
        aborted.fire();
        aborted.checkSputter();
        check(aborted.windup.isExpired() && aborted.data.isEmpty() && aborted.world.getModifiedValue()==0.01f
                && aborted.time.getModifiedValue()==100f,"Interrupted windup preserves unrelated time modifiers");
        var ai=new LonginiusShardRegression();
        ai.automated=true; ai.flux=1;
        ai.effect.advanceAfter(0.01f,ai.engine,ai.weapon);
        check(ai.blocked && ai.paid==0,"Autopilot waits for zero flux");
        var automaticGroup=new LonginiusShardRegression();
        automaticGroup.autofire=true; automaticGroup.selected=false; automaticGroup.flux=1;
        automaticGroup.effect.advanceAfter(0.01f,automaticGroup.engine,automaticGroup.weapon);
        check(automaticGroup.blocked && automaticGroup.paid==0,"Unselected autofire waits for zero flux");
        var miss=new LonginiusShardRegression();
        miss.targets.add(miss.target(3200,true));
        miss.begin(25000,0); miss.fire();
        miss.waitForImpact();
        check(miss.hits==0 && miss.delay==60,"Miss at range still recharges");
        check(miss.impulse!=null && Math.abs(miss.center.x-1500f)<0.1f,"Miss draws full range");
        var diagonal=new LonginiusShardRegression();
        diagonal.facing=135f;
        diagonal.time.modifyMult("freeze",100f);
        diagonal.world.modifyMult("freeze",0.01f);
        diagonal.begin(15000,0); diagonal.fire();
        check(Math.abs(diagonal.center.length()-1500f)<0.1f && diagonal.center.x<0
                && Math.abs(diagonal.center.x+diagonal.center.y)<0.1f,"Angled shot follows muzzle facing");
        diagonal.waitForImpact();
        check(diagonal.world.getModifiedValue()==0.01f && diagonal.time.getModifiedValue()==100f,
                "The existing time stop resumes");
        check(!diagonal.impulse.isExpired(),"Impact flare during the Facet's Time Freeze");
        diagonal.impulse.advance(0.55f*diagonal.world.getModifiedValue());
        check(!diagonal.impulse.isExpired(),"The slide continues past the previous half-second return");
        diagonal.impulse.advance(0.25f*diagonal.world.getModifiedValue());
        check(!diagonal.impulse.isExpired(),"The line survives the return during Time Freeze");
        diagonal.impulse.advance(0.25f*diagonal.world.getModifiedValue());
        check(diagonal.impulse.isExpired() && diagonal.world.getModifiedValue()==0.01f,
                "The taper ends without extending or canceling the Facet's Time Freeze");
        ramming();
        delay();
        penetration();
        armorPlate(2500f,true,true);
        armorPlate(1f,true,true);
        armorPlate(0f,true,false);
        armorPlate(2500f,false,false);
        freeze();
        System.out.println("PASS Left Hand Sword locked aim, muzzle glow, two-way white sweep, charge, overload sputter, recharge, impact-time hitscan, wreckage, fighters, asteroids, armor, gradual 20% slowdown, ram, delayed audio and Time Freeze");
    }
}
