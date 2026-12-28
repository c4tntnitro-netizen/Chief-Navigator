package chiefnavigator.quest;

import static chiefnavigator.quest.CampaignMaintenanceEventsRegression.check;
import static chiefnavigator.quest.CampaignMaintenanceEventsRegression.mock;
import chiefnavigator.console.RainbowChildren;
import com.fs.starfarer.api.*;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.JumpPointAPI.JumpDestination;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.fleet.FleetLogisticsAPI;
import com.fs.starfarer.api.impl.campaign.abilities.FractureJumpAbility;
import com.fs.starfarer.api.impl.campaign.ids.*;
import com.fs.starfarer.api.impl.campaign.rulecmd.missions.GateCMD;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.MutableValue;
import java.util.*;
import org.lazywizard.console.BaseCommand.CommandContext;
import org.lazywizard.console.BaseCommand.CommandResult;
import org.lwjgl.util.vector.Vector2f;

/** Drive the installed event bridge and native jump options with deterministic rolls. */
public final class CalvaryChildrenRegression {
    private static final class Rolls extends Random {
        int roll, index, count;
        @Override public int nextInt(int bound) {
            if (bound != 100) return index % bound;
            count++;
            return roll;
        }
    }

    private final Rolls rng = new Rolls();
    private int cycle = 210, month = 4;
    private float fuel = 60f, supplies = 100f;
    private boolean moving, oneClick, inHyper;
    private Object jump, leave;
    private SectorEntityToken target, arrival;
    private final MutableValue credits = new MutableValue(1000);
    private final List<EveryFrameScript> upkeep = new ArrayList<>(), after = new ArrayList<>();
    private final Map<String,Object> state = new HashMap<>();
    private final MemoryAPI memory = mock(MemoryAPI.class,(n,a)-> switch(n) {
        case "set" -> state.put((String)a[0],a[1]);
        case "unset" -> state.remove(a[0]);
        case "get" -> state.get(a[0]);
        case "contains" -> state.containsKey(a[0]);
        case "getInt" -> state.get(a[0]);
        case "getBoolean" -> Boolean.TRUE.equals(state.get(a[0]));
        default -> null;
    });
    private final CampaignClockAPI clock = mock(CampaignClockAPI.class,(n,a)-> switch(n) {
        case "getCycle" -> cycle;
        case "getMonth" -> month;
        case "convertToDays" -> (float)a[0] / 2;
        default -> null;
    });
    private final CargoAPI cargo = mock(CargoAPI.class,(n,a)->switch(n) {
        case "getCredits" -> credits;
        case "getFuel" -> fuel;
        case "removeFuel" -> fuel-=(float)a[0];
        case "addFuel" -> fuel+=(float)a[0];
        case "getSupplies" -> supplies;
        case "removeSupplies" -> supplies-=(float)a[0];
        case "addSupplies" -> supplies+=(float)a[0];
        default -> null;
    });
    private final FleetLogisticsAPI logistics = mock(FleetLogisticsAPI.class,(n,a)->switch(n) {
        case "getFuelCostPerLightYear" -> 5.1f;
        case "getTotalSuppliesPerDay" -> 8f;
        default -> null;
    });
    private final List<SectorEntityToken> arrivals = new ArrayList<>();
    private final StarSystemAPI origin = mock(StarSystemAPI.class,(n,a)->null);
    private final StarSystemAPI destination = mock(StarSystemAPI.class,(n,a)->
            n.equals("getJumpPoints") ? arrivals : null);
    private final LocationAPI hyper = mock(LocationAPI.class,(n,a)->switch(n) {
        case "getFleets" -> List.of();
        case "isHyperspace" -> true;
        default -> null;
    });
    private final SectorEntityToken exit = mock(SectorEntityToken.class,(n,a)->switch(n) {
        case "getContainingLocation" -> hyper;
        case "isInHyperspace" -> true;
        case "getLocationInHyperspace" -> new Vector2f(4000,0);
        default -> null;
    });
    private final JumpDestination link = new JumpDestination(exit,"Hyperspace");
    private final JumpPointAPI source = point(origin,false);
    private final CampaignFleetAPI player = mock(CampaignFleetAPI.class,(n,a)->switch(n) {
        case "getCargo" -> cargo;
        case "getContainingLocation" -> inHyper ? hyper : origin;
        case "getLocationInHyperspace" -> new Vector2f();
        case "getLogistics" -> logistics;
        case "isInHyperspaceTransition" -> moving;
        case "getCommanderStats" -> mock(MutableCharacterStatsAPI.class,(m,b)->null);
        case "getFleetData" -> mock(FleetDataAPI.class,(m,b)->m.equals("getMembersListCopy")?List.of():null);
        case "addScript" -> upkeep.add((EveryFrameScript)a[0]);
        case "hasScriptOfClass" -> upkeep.stream().anyMatch(s->s.getClass()==a[0]);
        default -> null;
    });
    private final CampaignUIAPI ui = mock(CampaignUIAPI.class,(n,a)->switch(n) {
        case "getCurrentCourseTarget" -> source;
        case "getUltimateCourseTarget" -> target;
        default -> null;
    });
    private final InteractionDialogAPI dialog = mock(InteractionDialogAPI.class,(n,a)->switch(n) {
        case "getInteractionTarget" -> source;
        case "getTextPanel" -> mock(TextPanelAPI.class,(m,b)->null);
        case "getVisualPanel" -> mock(VisualPanelAPI.class,(m,b)->null);
        case "getOptionPanel" -> mock(OptionPanelAPI.class,(m,b)-> {
            if (m.equals("addOption")) {
                if (b[1].toString().equals("JUMP_1")) jump=b[1];
                if (b[1].toString().equals("LEAVE")) leave=b[1];
            }
            return null;
        });
        default -> null;
    });
    private final CampaignMaintenanceEvents events;

    private JumpPointAPI point(StarSystemAPI system, boolean wormhole) {
        return mock(JumpPointAPI.class,(n,a)->switch(n) {
            case "getContainingLocation" -> system;
            case "getDestinations" -> List.of(link);
            case "isWormhole" -> wormhole;
            case "getMemoryWithoutUpdate" -> memory;
            default -> null;
        });
    }

    private CalvaryChildrenRegression() {
        Global.setSettings(mock(SettingsAPI.class,(n,a)->switch(n) {
            case "getModManager" -> mock(ModManagerAPI.class,(m,b)->null);
            case "getFloat" -> switch ((String)a[0]) {
                case "unitsPerLightYear" -> 1000f;
                case "gateTransitFuelCostMult" -> 0.5f;
                default -> 0f;
            };
            case "getString" -> "jump";
            case "getBoolean" -> "jumpPayEnabledExtModeOnly".equals(a[0])
                    || (oneClick && "oneClickJumpPoints".equals(a[0]));
            case "getColor" -> java.awt.Color.WHITE;
            default -> null;
        }));
        var bridge = new CampaignMaintenanceEventsRegression.Fixture();
        CampaignMaintenanceEvents.install();
        events = bridge.events();
        Global.setFactory(mock(FactoryAPI.class,(n,a)->n.equals("createCargo")?cargo:null));
        Global.setSector(mock(SectorAPI.class,(n,a)->switch(n) {
            case "getMemoryWithoutUpdate" -> memory;
            case "getPlayerFleet" -> player;
            case "getClock" -> clock;
            case "getCampaignUI" -> ui;
            case "getUIData" -> mock(PersistentUIDataAPI.class,(m,b)->m.equals("getCourseTarget")?target:null);
            case "addTransientScript" -> after.add((EveryFrameScript)a[0]);
            case "doHyperspaceTransition" -> {
                check(a[0]==player && a[1]==source && !moving,"One direct transition at the exit");
                arrival=((JumpDestination)a[2]).getDestination();
                moving=true;
                yield null;
            }
            default -> null;
        }));
        Misc.random=rng;
    }

    private void payments() {
        var tx = new PlayerMarketTransaction(null,null,null);
        tx.setCreditValue(-123.5f);
        events.reportPlayerMarketTransaction(tx);
        events.reportFleetTransitingGate(player,source,exit);
        events.reportEconomyMonthEnd();
        check(rng.count==0 && credits.get()==1000 && fuel==60,"No effects before boarding");
        state.put(CalvaryChildren.ABOARD,true);
        tx.setCreditValue(10f);
        events.reportPlayerMarketTransaction(tx);
        events.reportFleetTransitingGate(sourceFleet(),source,exit);
        events.reportFleetTransitingGate(player,null,exit);
        CalvaryChildren.fuel(player,CalvaryChildren.JUMP,0,rng);
        check(rng.count==0,"Sales, free transfers and other fleets skip the rolls");
        tx.setCreditValue(-123.5f);
        rng.roll=5;
        events.reportPlayerMarketTransaction(tx);
        check(credits.get()==1000,"5 is outside the five winning values");
        rng.roll=4;
        events.reportPlayerMarketTransaction(tx);
        events.reportPlayerMarketTransaction(tx);
        int cost=GateCMD.computeFuelCost(exit);
        events.reportFleetTransitingGate(player,source,exit);
        events.reportFleetTransitingGate(player,source,exit);
        check(cost>0 && fuel==60+cost && credits.get()==1123.5f && rng.count==3,
                "Independent gate and net purchase refunds once per month");
        month++;
        events.reportPlayerMarketTransaction(tx);
        check(credits.get()==1247,"New month reopens purchases");
    }

    private CampaignFleetAPI sourceFleet() { return mock(CampaignFleetAPI.class,(n,a)->null); }

    private void travel() {
        var campaign = new TreadmillCampaignPlugin();
        var pick = campaign.pickInteractionDialogPlugin(source);
        check(pick != null && pick.plugin instanceof CalvaryJumpDialog,"Player exit routing");
        check(campaign.pickInteractionDialogPlugin(point(origin,true))==null,"Keep wormhole behavior");
        var plugin=pick.plugin;
        fuel=50;
        plugin.init(dialog);
        check(jump!=null && leave!=null,"Native exit options");
        int rolls=rng.count;
        plugin.optionSelected(null,leave);
        check(!moving && fuel==50 && rolls==rng.count,"Leaving is not a jump");
        plugin.init(dialog);
        plugin.optionSelected(null,jump);
        check(moving && arrival==exit && fuel==50 && rolls+1==rng.count,"Unplotted jump refunded");
        moving=false;
        plugin.init(dialog);
        plugin.optionSelected(null,jump);
        check(moving && arrival==exit && fuel==45,"Second ordinary jump costs fuel");
        moving=false;
        oneClick=true;
        var a=point(destination,false);
        var b=point(destination,false);
        arrivals.addAll(List.of(point(destination,true),a,b));
        target=mock(SectorEntityToken.class,(n,args)->n.equals("getContainingLocation")?destination:null);
        rng.roll=1;
        plugin.init(dialog);
        check(moving && arrival==exit && fuel==40,"1 misses the 1% shortcut");
        moving=false;
        rng.roll=0;
        rng.index=1;
        plugin.init(dialog);
        check(moving && arrival==b && fuel==35 && link.getDestination()==exit,
                "One-click direct jump preserves fuel cost and native links");
        moving=false;
        month++;
        rng.index=0;
        state.put(MemFlags.STAR_SYSTEM_IN_ANCHOR_MEMORY,destination);
        target=mock(SectorEntityToken.class,(n,args)->switch(n) {
            case "hasTag" -> Tags.SYSTEM_ANCHOR.equals(args[0]);
            case "getMemoryWithoutUpdate" -> memory;
            default -> null;
        });
        plugin.init(dialog);
        check(moving && arrival==a && fuel==35,"System anchor course and simultaneous free jump");
        check(CalvaryJumpDialog.shortcut(source,source,source,rng)==null,"No local shortcut");
        arrivals.clear();
        check(CalvaryJumpDialog.shortcut(source,source,target,rng)==null,"No valid arrival");

        var transverse = new FractureJumpAbility() {
            @Override public String getId() { return Abilities.TRANSVERSE_JUMP; }
        };
        events.reportPlayerDeactivatedAbility(transverse,null);
        check(fuel==35,"Regular and transverse departures share the monthly refund");
        month++;
        moving=false;
        events.reportPlayerDeactivatedAbility(transverse,null);
        moving=true;
        inHyper=true;
        events.reportPlayerDeactivatedAbility(transverse,null);
        check(fuel==35,"Cancelled and inbound transverse jumps skip the roll");
        inHyper=false;
        events.reportPlayerDeactivatedAbility(transverse,null);
        check(fuel==40.1f,"Outbound transverse jumps refund the unrounded fare");
        moving=false;
    }

    private void supplies() {
        int start=rng.count;
        rng.roll=1;
        events.reportEconomyMonthEnd();
        rng.roll=0;
        events.reportEconomyMonthEnd();
        check(upkeep.isEmpty() && rng.count==start+1,"Only one monthly roll even on reload");
        month++;
        events.reportEconomyMonthEnd();
        events.reportEconomyMonthEnd();
        check(upkeep.size()==1 && rng.count==start+2,"Successful monthly supply roll");
        var script=upkeep.get(0);
        script.advance(0.25f);
        cargo.removeSupplies(1f);
        cargo.removeSupplies(30f);
        after.get(0).advance(0.25f);
        check(supplies==70 && !script.isDone(),"Repairs and upkeep covered, deliberate spending preserved");
        supplies=0;
        script.advance(0.125f);
        check(supplies>0,"Keep repairs running with an empty hold");
        cargo.removeSupplies(0.5f);
        after.get(0).advance(0.125f);
        check(supplies==0 && after.size()==1,"Temporary supply returned");
        month++;
        events.reportEconomyMonthEnd();
        check(script.isDone() && after.get(0).isDone() && upkeep.size()==1 && rng.count==start+2,
                "One full month followed by cycle cooldown");
        cycle++;
        month=1;
        events.reportEconomyMonthEnd();
        check(upkeep.size()==2,"Next cycle eligible");
        state.remove(CalvaryChildren.ABOARD);
        check(upkeep.get(1).isDone(),"Effects end if children leave");
    }

    private void rainbow() throws Exception {
        var command=new RainbowChildren();
        var map=CommandContext.CAMPAIGN_MAP;
        var rows=java.nio.file.Files.readAllLines(java.nio.file.Path.of("data/console/commands.csv"));
        check(rows.stream().filter(row->row.startsWith("RainbowChildren,"+RainbowChildren.class.getName()+",")).count()==1,
                "Registered once");
        check(command.runCommand("",CommandContext.COMBAT_MISSION)==CommandResult.WRONG_CONTEXT
                && command.runCommand("maybe",map)==CommandResult.BAD_SYNTAX && state.isEmpty(),"Campaign only");
        rng.roll=99;
        check(command.runCommand("",map)==CommandResult.SUCCESS && CalvaryChildren.rainbow()
                && !CalvaryChildren.aboard(),"Guarantees before rescue leave the story alone");
        command.runCommand("",map);
        check(upkeep.size()==1 && !upkeep.get(0).isDone(),"Immediate upkeep, no stacking");
        var tx=new PlayerMarketTransaction(null,null,null);
        tx.setCreditValue(-120);
        int fare=GateCMD.computeFuelCost(exit);
        for (int i=0;i<2;i++) {
            events.reportPlayerMarketTransaction(tx);
            events.reportFleetTransitingGate(player,source,exit);
        }
        tx.setCreditValue(20);
        events.reportPlayerMarketTransaction(tx);
        events.reportFleetTransitingGate(sourceFleet(),source,exit);
        check(credits.get()==1240 && fuel==60+2*fare,"Repeated paid refunds only");

        var plugin=new TreadmillCampaignPlugin().pickInteractionDialogPlugin(source).plugin;
        oneClick=true;
        fuel=50;
        plugin.init(dialog);
        check(moving && arrival==exit && fuel==50,"Unplotted departure refunded");
        var landing=point(destination,false);
        arrivals.add(landing);
        target=mock(SectorEntityToken.class,(n,a)->n.equals("getContainingLocation")?destination:null);
        for (int i=0;i<2;i++) {
            moving=false;
            plugin.init(dialog);
            check(moving && arrival==landing && fuel==50,"Every valid plotted departure is direct and refunded");
        }
        arrivals.clear();
        check(CalvaryJumpDialog.shortcut(source,source,target,rng)==null,"Still requires a working jump point");
        var transverse=new FractureJumpAbility() {
            @Override public String getId() { return Abilities.TRANSVERSE_JUMP; }
        };
        events.reportPlayerDeactivatedAbility(transverse,null);
        events.reportPlayerDeactivatedAbility(transverse,null);
        check(Math.abs(fuel-60.2f)<0.001f,"Transverse refunds repeat in the same month");
        moving=false;

        var script=upkeep.get(0);
        for (int i=0;i<14;i++) {
            if (++month>12) { month=1; cycle++; }
            events.reportEconomyMonthEnd();
            script.advance(0.25f);
            cargo.removeSupplies(1f);
            after.get(0).advance(0.25f);
            check(!script.isDone() && supplies==100 && upkeep.size()==1 && after.size()==1,"Continuous upkeep");
        }
        check(rng.count==0,"No chance rolls");
        upkeep.clear();
        after.clear();
        CalvaryChildren.ensureRainbowUpkeep();
        CalvaryChildren.ensureRainbowUpkeep();
        check(upkeep.size()==1 && !upkeep.get(0).isDone(),"Restore missing upkeep once on load");
        check(command.runCommand("off",map)==CommandResult.SUCCESS && upkeep.get(0).isDone()
                && !CalvaryChildren.effectsActive() && state.isEmpty(),"No story changes or cooldowns");

        upkeep.clear();
        state.put(CalvaryChildren.ABOARD,true);
        rng.roll=0;
        events.reportEconomyMonthEnd();
        tx.setCreditValue(-20);
        events.reportPlayerMarketTransaction(tx);
        var stamps=Map.copyOf(state);
        command.runCommand("on",map);
        events.reportPlayerMarketTransaction(tx);
        command.runCommand("off",map);
        events.reportPlayerMarketTransaction(tx);
        check(credits.get()==1280 && stamps.equals(state) && upkeep.size()==1 && !upkeep.get(0).isDone(),
                "Bypass existing cooldowns and preserve the natural supply month on disable");
        month++;
        check(upkeep.get(0).isDone(),"Original expiry restored");
    }

    public static void main(String[] args) throws Exception {
        var test=new CalvaryChildrenRegression();
        test.payments();
        test.travel();
        test.supplies();
        new CalvaryChildrenRegression().rainbow();
        System.out.println("Calvary children passed: native jumps, gate, purchases, upkeep, normal limits and RainbowChildren");
    }
}
