package chiefnavigator.quest;

import static chiefnavigator.quest.CampaignMaintenanceEventsRegression.check;
import static chiefnavigator.quest.CampaignMaintenanceEventsRegression.mock;
import chiefnavigator.console.StartCalvary;
import data.campaign.rulecmd.ChiefNavigatorCalvaryWake;
import com.fs.starfarer.api.*;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI;
import com.fs.starfarer.api.campaign.comm.IntelManagerAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin.DerelictShipData;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.ShipRecoverySpecialData;
import com.fs.starfarer.api.impl.campaign.ids.*;
import com.fs.starfarer.api.impl.campaign.intel.misc.CryosleeperIntel;
import com.fs.starfarer.api.impl.campaign.procgen.SalvageEntityGenDataSpec;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireBest;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.SalvageGenFromSeed;
import chiefnavigator.weapons.LonginiusShard;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.impl.campaign.DebugFlags;
import com.fs.starfarer.api.ui.IntelUIAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.campaign.CircularOrbit;
import com.fs.starfarer.campaign.rules.Memory;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import org.lazywizard.console.BaseCommand.CommandContext;
import org.lazywizard.console.BaseCommand.CommandResult;
import org.lwjgl.util.vector.Vector2f;

/** Exercise the installed mod's real discovery, reciprocal jump helpers and Intel lifecycle. */
public final class CalvaryRegression {
    private static final String OUTER = "chief_navigator_orion_frontier_";
    private static final String WIDER = OrionKnotChartPanelPlugin.WIDER_KNOT;
    private static final String ID = CalvaryDiscovery.ID;
    private final List<StarSystemAPI> worlds = new ArrayList<>();
    private final List<CalvaryIntel> intel = new ArrayList<>();
    private final List<CryosleeperIntel> sleeperIntel = new ArrayList<>();
    private final List<EveryFrameScript> pending = new ArrayList<>();
    private final Map<String,JumpPointAPI> jumps = new HashMap<>();
    private final Map<String,List<JumpPointAPI.JumpDestination>> links = new HashMap<>();
    private final Set<String> open = new HashSet<>(), tags = new HashSet<>();
    private final Set<String> flags = new HashSet<>(Set.of(MenelausTrial.FINAL_DEBRIEF_COMPLETE,
            "$chief_navigator_odyssey_authored_system_v1", "$chief_navigator_orion_frontier_v2"));
    private final Vector2f position = new Vector2f(), offset = new Vector2f();
    private final Map<Object,Object> values = new HashMap<>();
    private final MemoryAPI memory = mock(MemoryAPI.class, (n,a) -> switch (n) {
        case "set" -> { values.put(a[0], a[1]); yield flags.add((String)a[0]); }
        case "getString" -> values.get(a[0]);
        case "getBoolean", "contains" -> flags.contains(a[0]);
        default -> null;
    });
    private final LocationAPI hyper = mock(LocationAPI.class, (n,a) -> switch (n) {
        case "getAllEntities", "getJumpPoints" -> List.of();
        case "getEntityById" -> jumps.get(a[0]);
        case "addEntity" -> jumps.put(((JumpPointAPI)a[0]).getId(),(JumpPointAPI)a[0]);
        default -> null;
    });
    private final SectorEntityToken center = mock(SectorEntityToken.class,(n,a)->null);
    private final StarSystemAPI calvary = mock(StarSystemAPI.class, this::system);
    private LocationAPI current = hyper;
    private String texture, id;
    private Object trigger;
    private int created, anchors, retiring;
    private int sceneAttempts;
    private boolean dialogOpen, allowScene;
    private int formations, drops;
    private FleetMemberAPI flagship;
    private String patrolName;
    private final Map<String,FleetMemberAPI> roster = new LinkedHashMap<>();
    private final Vector2f fleetPosition = new Vector2f(-1,-1);
    private Memory patrolMemory;
    private FleetAssignment order;
    private CircularOrbit orbit;
    private SectorEntityToken pursuit;
    private boolean movementDisabled;
    private BattleAPI activeBattle;
    private Object defended;
    private CampaignFleetAPI patrol;
    private CustomCampaignEntityAPI sleeper;
    private SalvageEntityGenDataSpec salvageSpec;
    private final Vector2f sleeperPosition = new Vector2f(-1,-1);
    private final Set<String> sleeperTags=new HashSet<>();
    private final Map<Object,Object> sleeperValues=new HashMap<>();
    private final Map<String,CustomCampaignEntityAPI> wrecks=new LinkedHashMap<>();

    private CustomCampaignEntityAPI addWreck(Object[] args) {
        String key=(String)args[0];
        check(Factions.NEUTRAL.equals(args[3]) && args[4] instanceof DerelictShipData,"Native derelict");
        var ship=((DerelictShipData)args[4]).ship;
        var location=new Vector2f();
        var data=new HashMap<Object,Object>();
        var local=mock(MemoryAPI.class,(n,a)->switch(n) {
            case "set" -> data.put(a[0],a[1]);
            case "get" -> data.get(a[0]);
            default -> null;
        });
        var wreck=mock(CustomCampaignEntityAPI.class,(n,a)->switch(n) {
            case "getId" -> key;
            case "setDiscoverable","setSensorProfile" -> data.put(n,a[0]);
            case "isDiscoverable" -> !data.containsKey("setDiscoverable") || data.get("setDiscoverable")!=null;
            case "getSensorProfile" -> data.containsKey("setSensorProfile") && data.get("setSensorProfile")==null?0f:1f;
            case "getMemoryWithoutUpdate" -> local;
            case "setFixedLocation" -> { location.set((float)a[0],(float)a[1]); yield null; }
            case "getLocation" -> location;
            case "getName" -> ship.variantId;
            default -> null;
        });
        check(wrecks.put(key,wreck)==null,"Unique derelict ID");
        return wreck;
    }

    private void checkWrecks() {
        var counts=new HashMap<String,Integer>();
        for(var wreck:wrecks.values()) {
            check(!wreck.isDiscoverable() && wreck.getSensorProfile()==0f,"Visible with the Cryosleeper");
            var local=wreck.getMemoryWithoutUpdate();
            var recovery=(ShipRecoverySpecialData)local.get(MemFlags.SALVAGE_SPECIAL_DATA);
            check(local.get(MemFlags.SALVAGE_SEED)!=null && recovery.ships.size()==1
                    && Boolean.FALSE.equals(recovery.storyPointRecovery),"Ordinary recovery on every wreck");
            var variant=recovery.ships.get(0).variantId;
            check(variant.equals(wreck.getName()),"Recovered ship matches the wreck");
            counts.merge(variant,1,Integer::sum);
            var p=Vector2f.sub(wreck.getLocation(),sleeper.getLocation(),null);
            check(p.length()>350f && p.length()<520f && (p.y>=0 || Math.abs(p.x)>200f),
                    "Wreck near the Cryosleeper with room for Ish and the southern approach");
            for(var other:wrecks.values()) if (other!=wreck) {
                check(Vector2f.sub(wreck.getLocation(),other.getLocation(),null).length()>300f,"Separated derelicts");
            }
        }
        check(counts.equals(Map.of("scarab_Experimental",4,"anubis_Standard",2)),"Calvary derelict roster");
    }

    private CustomCampaignEntityAPI addSleeper(Object[] args) {
        check(sleeper==null && Entities.DERELICT_CRYOSLEEPER.equals(args[2])
                && Factions.DERELICT.equals(args[3]),"One vanilla Domain-era Cryosleeper");
        sleeperTags.add(Tags.HAS_INTERACTION_DIALOG);
        var local=mock(MemoryAPI.class,(n,a)->switch(n) {
            case "set" -> sleeperValues.put(a[0],a[1]);
            case "unset" -> sleeperValues.remove(a[0]);
            case "contains" -> sleeperValues.containsKey(a[0]);
            case "getLong" -> sleeperValues.get(a[0]);
            case "getBoolean" -> Boolean.TRUE.equals(sleeperValues.get(a[0]));
            default -> null;
        });
        sleeper=mock(CustomCampaignEntityAPI.class,(n,a)->switch(n) {
            case "getId" -> args[0];
            case "getCustomEntityType" -> args[2];
            case "getFaction" -> mock(FactionAPI.class,(m,b)->m.equals("getId")?args[3]:null);
            case "getMemoryWithoutUpdate" -> local;
            case "getLocation" -> sleeperPosition;
            case "getRadius" -> 96f;
            case "setLocation" -> { sleeperPosition.set((float)a[0],(float)a[1]); yield null; }
            case "addTag" -> sleeperTags.add((String)a[0]);
            case "removeTag" -> sleeperTags.remove(a[0]);
            case "hasTag" -> sleeperTags.contains(a[0]);
            default -> null;
        });
        return sleeper;
    }

    private void checkSleeper(boolean unlocked) {
        check(sleeper!=null && sleeperPosition.lengthSquared()==0 && tags.contains(Tags.THEME_DERELICT_CRYOSLEEPER)
                && sleeperValues.containsKey(MemFlags.SALVAGE_SEED),"Seeded Cryosleeper at Calvary's center");
        check(sleeper.hasTag(Tags.NON_CLICKABLE)!=unlocked && sleeper.hasTag(Tags.HAS_INTERACTION_DIALOG)==unlocked,
                "Cryosleeper access after victory only");
        check(sleeper.getMemoryWithoutUpdate().getBoolean("$defenderFleetDefeated")==unlocked,
                "Facet replaces the vanilla Guardian");
    }

    private PersonAPI core() {
        String[] personality = {null};
        return mock(PersonAPI.class,(n,a)->switch(n) {
            case "setPersonality" -> personality[0]=(String)a[0];
            case "getPersonalityAPI" -> mock(com.fs.starfarer.api.characters.PersonalityAPI.class,
                    (m,b)->m.equals("getId")?personality[0]:null);
            default -> null;
        });
    }

    private FleetMemberAPI ship(String variant) {
        PersonAPI[] captain = new PersonAPI[1];
        String[] name = {variant};
        var member = mock(FleetMemberAPI.class,(n,a) -> switch(n) {
            case "getId" -> "member-" + variant;
            case "getShipName" -> name[0];
            case "setShipName" -> name[0]=(String)a[0];
            case "setCaptain" -> captain[0]=(PersonAPI)a[0];
            case "getCaptain" -> captain[0];
            case "getRepairTracker" -> mock(RepairTrackerAPI.class,(m,b)->null);
            default -> null;
        });
        check(roster.put(variant,member)==null,"Duplicate Omega ship");
        return member;
    }

    private CampaignFleetAPI formation(String name) {
        patrolName=name;
        patrolMemory=new Memory();
        order=null;
        defended=null;
        orbit=null;
        movementDisabled=false;
        var data=mock(FleetDataAPI.class,(n,a)->switch(n) {
            case "addFleetMember" -> ship((String)a[0]);
            case "setFlagship" -> flagship=(FleetMemberAPI)a[0];
            case "getMembersListCopy" -> new ArrayList<>(roster.values());
            default -> null;
        });
        return mock(CampaignFleetAPI.class,(n,a)->{
            switch(n) {
                case "getId": return ID+"_omega";
                case "getFaction": return mock(FactionAPI.class,(m,b)->m.equals("getEntityNamePrefix")?"Omega":null);
                case "getName": return patrolName;
                case "setName": patrolName=(String)a[0]; break;
                case "getCurrentAssignment": return defended==null?null:mock(FleetAssignmentDataAPI.class,(m,b)->switch(m){
                    case "getAssignment" -> order;
                    case "getTarget" -> defended;
                    default -> null;
                });
                case "clearAssignments": defended=null; order=null; break;
                case "getFleetData": return data;
                case "getMemoryWithoutUpdate": return patrolMemory;
                case "getBattle": return activeBattle;
                case "getLocation": return fleetPosition;
                case "getRadius": return 34f;
                case "setDoNotAdvanceAI": movementDisabled=Boolean.TRUE.equals(a[0]); break;
                case "setInteractionTarget": pursuit=(SectorEntityToken)a[0]; break;
                case "getOrbitFocus": return orbit==null?null:orbit.getFocus();
                case "getCircularOrbitRadius": return orbit==null?0f:orbit.getRadius();
                case "setCircularOrbit":
                    orbit=new CircularOrbit(patrol,(SectorEntityToken)a[0],(float)a[2],(float)a[1])
                            .setPeriod((float)a[3]);
                    break;
                case "setAI": case "setFaction": case "setNoEngaging":
                    throw new AssertionError("Preserve Omega affiliation and player-initiated combat");
                case "setLocation": fleetPosition.set((float)a[0],(float)a[1]); break;
                case "addAssignment":
                    order=(FleetAssignment)a[0];
                    defended=a[1]; break;
            }
            return null;
        });
    }

    private void checkOrbit() {
        check(formations==1 && movementDisabled && pursuit==null
                && order==FleetAssignment.ORBIT_PASSIVE && defended==sleeper,
                "Ish remains beside the sleeper without pursuing passing fleets");
        check(orbit!=null && orbit.getFocus()==sleeper && orbit.getOrbitalPeriod()==20f
                && Math.abs(fleetPosition.length()-sleeper.getRadius()-patrol.getRadius()-10f)<.01f,
                "Native orbit leaves ten units between fleet and sleeper");
        check(!patrolMemory.contains(MemFlags.MEMORY_KEY_MAKE_HOSTILE)
                && !patrolMemory.contains(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE)
                && !patrolMemory.contains(MemFlags.MEMORY_KEY_PURSUE_PLAYER)
                && !patrolMemory.contains(MemFlags.FLEET_PATROL_DISTANCE)
                && patrolMemory.getBoolean(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE)
                && patrolMemory.getBoolean(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE+"_"+Factions.PLAYER)
                && patrolMemory.getBoolean(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE)
                && patrolMemory.getBoolean(MemFlags.FLEET_IGNORES_OTHER_FLEETS)
                && patrolMemory.getBoolean(MemFlags.FLEET_IGNORED_BY_OTHER_FLEETS),
                "Neutral to the player and ignores unrelated fleets");
        check(patrolMemory.getBoolean(MemFlags.MEMORY_KEY_NO_REP_IMPACT)
                && patrolMemory.getBoolean(MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY)
                && patrolMemory.getBoolean(MemFlags.MEMORY_KEY_NO_JUMP),
                "Keep the original encounter restrictions");
        check(patrolMemory.getBoolean("$chief_navigator_calvary_ish")
                && patrolMemory.getBoolean(FleetInteractionDialogPluginImpl.DO_NOT_AUTO_SHOW_FC_PORTRAIT)
                && patrolMemory.getBoolean(MemFlags.MEMORY_KEY_SKIP_TRANSPONDER_STATUS_INFO),
                "Ish uses the Omega signal without a human captain or transponder warning");
    }

    private Object system(String n, Object[] a) {
        switch(n) {
            case "getMemoryWithoutUpdate": return memory;
            case "getOptionalUniqueId": return id;
            case "setOptionalUniqueId": id=(String)a[0]; break;
            case "getLocation": return position;
            case "initNonStarCenter": case "getCenter": return center;
            case "generateAnchorIfNeeded": anchors++; break;
            case "addTag": tags.add((String)a[0]); break;
            case "hasTag": return tags.contains(a[0]);
            case "getTags": return tags;
            case "setBackgroundTextureFilename": texture=(String)a[0]; break;
            case "getBackgroundTextureFilename": return texture;
            case "isCurrentLocation": return current==calvary;
            case "setBackgroundOffset": offset.set((float)a[0],(float)a[1]); break;
            case "getName": return "Calvary";
            case "getEntityById":
                if (wrecks.containsKey(a[0])) return wrecks.get(a[0]);
                if (sleeper!=null && sleeper.getId().equals(a[0])) return sleeper;
                if (patrol!=null && patrol.getId().equals(a[0])) return patrol;
                return jumps.get(a[0]);
            case "addCustomEntity":
                if (Entities.WRECK.equals(a[2])) return addWreck(a);
                return addSleeper(a);
            case "addEntity":
                if (a[0] instanceof CampaignFleetAPI f) { patrol=f; formations++; }
                else jumps.put(((JumpPointAPI)a[0]).getId(), (JumpPointAPI)a[0]);
                break;
        }
        return null;
    }

    private StarSystemAPI world(String name, boolean wider, boolean entered) {
        return mock(StarSystemAPI.class,(n,a)->switch(n) {
            case "getOptionalUniqueId" -> name;
            case "isEnteredByPlayer" -> entered || DebugFlags.ALLOW_VIEW_UNEXPLORED_SYSTEM_MAP;
            case "getLastPlayerVisitTimestamp" -> entered ? 5000L : 0L;
            case "getMemoryWithoutUpdate" -> memory;
            case "getLocation" -> new Vector2f(152000, -93000);
            case "hasTag" -> wider && WIDER.equals(a[0]);
            default -> null;
        });
    }

    private JumpPointAPI jump(String key) {
        var destinations = new ArrayList<JumpPointAPI.JumpDestination>();
        links.put(key, destinations);
        return mock(JumpPointAPI.class,(n,a)->switch(n) {
            case "getId" -> key;
            case "getDetectedRangeMod" -> new StatBonus();
            case "getDestinations" -> destinations;
            case "forceOpen" -> open.add(key);
            case "addDestination" -> destinations.add((JumpPointAPI.JumpDestination)a[0]);
            default -> null;
        });
    }

    private CalvaryRegression(int total, int visited) {
        worlds.add(world(OdysseyExpanseSystem.SYSTEM_ID, false, true));
        worlds.add(world("another_mod",true,true));
        worlds.add(world(OUTER+"700",false,true));
        for (int i=0;i<total;i++) worlds.add(world(OUTER+i,true,i<visited));
        var fleet=mock(CampaignFleetAPI.class,(n,a)->n.equals("getContainingLocation")?current:null);
        var ui=mock(CampaignUIAPI.class,(n,a)->switch(n) {
            case "isShowingDialog" -> dialogOpen;
            case "showInteractionDialog" -> {
                check(a[1]==fleet && a[0] instanceof RuleBasedDialog,"Discovery uses the player's fleet and rules");
                sceneAttempts++;
                yield allowScene;
            }
            default -> null;
        });
        var manager=mock(IntelManagerAPI.class,(n,a)->switch(n) {
            case "getIntel" -> a[0]==CryosleeperIntel.class ? sleeperIntel : intel;
            case "hasIntelOfClass" -> !intel.isEmpty();
            case "addIntel" -> {
                if (a[0] instanceof CryosleeperIntel marker) yield sleeperIntel.add(marker);
                check(Boolean.TRUE.equals(a[1]),"Do not announce Calvary before Sinni speaks");
                yield intel.add((CalvaryIntel)a[0]);
            }
            case "removeIntel" -> sleeperIntel.remove(a[0]);
            default -> null;
        });
        Global.setFactory(mock(FactoryAPI.class,(n,a)->switch(n) {
            case "createJumpPoint" -> jump((String)a[0]);
            case "createEmptyFleet" -> {
                check(Factions.OMEGA.equals(a[0]),"Keep the Omega fleet and its officers");
                yield formation((String)a[1]);
            }
            default -> null;
        }));
        Global.setSettings(mock(SettingsAPI.class,(n,a)-> switch(n) {
            case "getModManager" -> mock(ModManagerAPI.class,(method,args)->null);
            case "getScreenWidth" -> 2560f;
            case "getScreenHeight" -> 1440f;
            case "getScreenScaleMult" -> 1f;
            case "getSpec" -> Entities.DERELICT_CRYOSLEEPER.equals(a[1])?salvageSpec:null;
            default -> null;
        }));
        var sinniMemory=new Memory();
        sinniMemory.set("$chatterChar",SinniContact.PERSON_ID);
        var sinni=mock(PersonAPI.class,(n,a)->switch(n) {
            case "getId" -> SinniContact.PERSON_ID;
            case "getMemoryWithoutUpdate" -> sinniMemory;
            case "getPortraitSprite" -> "sinni.png";
            default -> null;
        });
        var people=mock(ImportantPeopleAPI.class,(n,a)->
                n.equals("getPerson") && SinniContact.PERSON_ID.equals(a[0]) ? sinni : null);
        Global.setSector(mock(SectorAPI.class,(n,a)->{
            switch(n) {
                case "getImportantPeople": return people;
                case "getMemoryWithoutUpdate": return memory;
                case "getClock": return mock(CampaignClockAPI.class,(m,b)->null);
                case "getFaction": return mock(FactionAPI.class,(m,b)->m.equals("pickRandomShipName")?"Derelict":null);
                case "getGenericPlugins": return mock(GenericPluginManagerAPI.class,(m,b)->null);
                case "getStarSystems": return worlds;
                case "getStarSystem": return worlds.stream().filter(w->a[0].equals(w.getOptionalUniqueId())).findFirst().orElse(null);
                case "getEntityById": return jumps.get(a[0]);
                case "getPlayerFleet": return fleet;
                case "getCampaignUI": return ui;
                case "getPluginPicker": return mock(PluginPickerAPI.class,(m,b)->
                        m.equals("pickAICoreOfficerPlugin") ? mock(AICoreOfficerPlugin.class,
                                (method,args)->method.equals("createPerson")?core():null) : null);
                case "getHyperspace": return hyper;
                case "getIntelManager": return manager;
                case "createStarSystem": created++; worlds.add(calvary); return calvary;
                case "hasTransientScript": return pending.stream().anyMatch(s->s.getClass()==a[0]);
                case "addTransientScript": pending.add((EveryFrameScript)a[0]); break;
                case "addScript": retiring++; break;
                case "layInCourseFor": throw new AssertionError("Opening the Calvary chart changed the fleet's course");
            }
            return null;
        }));
    }

    private void runEvent() {
        CalvaryDiscovery.locationChanged(current,true);
        for (var script:List.copyOf(pending)) script.advance(0.1f);
        pending.removeIf(EveryFrameScript::isDone);
    }

    private void checkTravel() {
        check(flags.contains(CalvaryDiscovery.SCENE_PENDING),"New discovery queues Sinni once");
        dialogOpen=true;
        runEvent();
        check(sceneAttempts==0 && pending.size()==1 && pending.get(0).runWhilePaused(),"Wait for the current dialog");
        pending.clear(); // Reload before Sinni can speak.
        runEvent();
        check(sceneAttempts==0 && pending.size()==1,"Restore the pending discovery");
        dialogOpen=false;
        runEvent();
        check(sceneAttempts==1 && pending.size()==1,"Retry when the UI declines the dialog");
        allowScene=true;
        runEvent();
        check(sceneAttempts==2 && pending.isEmpty(),"One accepted scene");
        flags.remove(CalvaryDiscovery.SCENE_PENDING); // Cleared by the course rule, exercised below.
        checkWrecks();
        check(created==1 && anchors==1 && ID.equals(id) && tags.contains(WIDER),"One charted system");
        checkSleeper(false);
        checkOrbit();
        check(roster.keySet().equals(Set.of("chief_navigator_time_freeze_facet_Attack",
                "tesseract_Attack","tesseract_Defense")),"Facet and both guards");
        check(flagship==roster.get("chief_navigator_time_freeze_facet_Attack")
                && Personalities.STEADY.equals(flagship.getCaptain().getPersonalityAPI().getId()),"Steady Facet flagship");
        check("Ish".equals(patrol.getName()) && "Ish".equals(flagship.getShipName()),"Ish on the map and in combat");
        check(position.x<150000-21200 && position.y< -94000-15350,"Southwest of saved Knot");
        check(CalvaryDiscovery.BACKGROUND.equals(texture),"Selected artwork");
        var in=CalvaryDiscovery.ENTRANCE;
        var out=CalvaryDiscovery.EXIT;
        check(open.equals(Set.of(in,out)) && jumps.size()==2,"Both ends open");
        check(links.get(in).size()==1 && links.get(in).get(0).getDestination()==jumps.get(out),"Inbound");
        check(links.get(out).size()==1 && links.get(out).get(0).getDestination()==jumps.get(in),"Outbound");
        check(intel.size()==1 && intel.get(0).getMapLocation(null)==jumps.get(in),"Quest marker");
        var buttons=new ArrayList<Object>();
        var panel=mock(TooltipMakerAPI.class,(n,a)->{
            if(n.equals("addButton")) {
                check("Sinni's Orion Knot Maxima Map".equals(a[0]) && a.length==7
                        && OrionKnotMapDialog.MAXIMA_TEXT.equals(a[2]),"Calvary uses the red Maxima button");
                buttons.add(a[1]);
            }
            return null;
        });
        intel.get(0).createSmallDescription(panel,320f,700f);
        check(buttons.equals(List.of("chief_navigator_calvary_chart")),"Only Sinni's Orion Knot map button remains");
        var ui=mock(IntelUIAPI.class,(n,a)->{if(n.equals("showDialog")) trigger=a[1]; return null;});
        intel.get(0).buttonPressConfirmed(buttons.get(0),ui);
        check("ChiefNavigatorSinniOrionKnotMap".equals(trigger),"Intel opens Sinni's map");
        patrol.setName("Old patrol");
        flagship.setShipName("Generated name");
        orbit.setCurrAngle(113f);
        var savedOrbit=orbit;
        runEvent();
        checkOrbit();
        check(savedOrbit==orbit && orbit.getCurrAngle()==113f,"Reload preserves orbital phase");
        check("Ish".equals(patrol.getName()) && "Ish".equals(flagship.getShipName())
                && roster.get("tesseract_Attack").getShipName().equals("tesseract_Attack")
                && roster.get("tesseract_Defense").getShipName().equals("tesseract_Defense"),
                "Loading an older campaign renames only Ish and its fleet");
        check(pending.isEmpty() && sceneAttempts==2 && intel.size()==1 && created==1,"No duplicate on reload");
        current=calvary;
        runEvent(); runEvent();
        check(retiring==1 && intel.get(0).isEnding() && intel.get(0).getMapLocation(null)==null,"Arrival once");
        check(pending.size()==1 && pending.get(0).runWhilePaused() && offset.x==0 && offset.y==560,"Paused 16:9 framing");
        current=hyper;
        runEvent();
        check(pending.isEmpty() && jumps.size()==2 && anchors==1,"Exit preserves travel and stops framing");
        check(formations==1,"No reinforcement on entry or load");
        checkSleeper(false);
    }

    private void checkDrop() throws Exception {
        var winner=new FleetEncounterContextPlugin.DataForEncounterSide(Global.getSector().getPlayerFleet());
        var victory=new boolean[]{false};
        var battle=mock(BattleAPI.class,(n,a)->n.equals("isOnPlayerSide")?victory[0]:null);
        var encounter=mock(FleetEncounterContextPlugin.class,(n,a)->switch(n){
            case "getWinnerData" -> winner;
            case "getBattle" -> battle;
            default -> null;
        });
        var cargo=mock(CargoAPI.class,(n,a)->{
            if(n.equals("addWeapons")){
                check(a[0].equals(LonginiusShard.ID),"Correct drop");
                drops+=(int)a[1];
            }
            return null;
        });
        winner.addEnemy(roster.get("tesseract_Attack"), FleetEncounterContextPlugin.Status.DESTROYED);
        victory[0]=true;
        CalvaryOmega.addLoot(encounter,cargo);
        check(drops==0,"Guards do not drop Left Hand Sword");
        checkSleeper(false);
        winner.addEnemy(flagship,FleetEncounterContextPlugin.Status.DISABLED);
        victory[0]=false;
        CalvaryOmega.addLoot(encounter,cargo);
        check(drops==0,"Player must win");
        checkSleeper(false);
        victory[0]=true;
        CalvaryOmega.addLoot(encounter,cargo);
        checkSleeper(true);
        check(!sleeperValues.containsKey("$usable"),"Calvary does not enable colony cryorevival");
        // Run the game's defender generator with its guaranteed Cryosleeper defense roll.
        salvageSpec=new SalvageEntityGenDataSpec(new org.json.JSONObject()
                .put("id",Entities.DERELICT_CRYOSLEEPER).put("stationRole","").put("defFaction",Factions.DERELICT)
                .put("probDefenders",1).put("minStr",20).put("maxStr",20));
        var dialog=mock(InteractionDialogAPI.class,(n,a)->n.equals("getInteractionTarget")?sleeper:null);
        check(new SalvageGenFromSeed().execute("sal_derelictDefault",dialog,List.of(),
                        Map.of(MemKeys.LOCAL,sleeper.getMemoryWithoutUpdate()))
                && Boolean.FALSE.equals(sleeperValues.get("$hasDefenders"))
                && !sleeperValues.containsKey("$defenderFleet"),"Vanilla exploration skips the second Guardian");
        sleeperValues.put("$usable",true);
        var otherMarker=new CryosleeperIntel(mock(SectorEntityToken.class,(n,a)->null),null);
        new CryosleeperIntel(sleeper,null);
        check(sleeperIntel.size()==2,"Simulate two previously explored cryosleepers");
        CalvaryOmega.addLoot(encounter,cargo);
        runEvent();
        checkSleeper(true);
        check(!sleeperValues.containsKey("$usable") && !CalvaryChildren.aboard(),
                "Old native exploration is retired without boarding the children");
        check(sleeperIntel.equals(List.of(otherMarker)),"Only Calvary loses its colony marker");
        check(drops==1 && formations==1,"One Left Hand Sword and permanent defeat");
        // A pre-Cryosleeper save that already defeated the Facet.
        sleeper=null; sleeperTags.clear(); sleeperValues.clear(); patrol=null;
        runEvent(); runEvent();
        checkSleeper(true);
        check(formations==1 && drops==1,"Earlier victory opens the new Cryosleeper without respawning the fleet");
        var wake = new ChiefNavigatorCalvaryWake();
        check(wake.execute("home",dialog,List.of(),Map.of()) && CalvaryChildren.aboard(),
                "The revival ending brings the children aboard");
        runEvent();
        check(sleeper.hasTag(Tags.NON_CLICKABLE) && !sleeper.hasTag(Tags.HAS_INTERACTION_DIALOG)
                && !sleeperValues.containsKey("$usable") && !wake.execute("home",dialog,List.of(),Map.of()),
                "Spent sleeper stays closed on reload");
    }

    private static void checkConsole() throws Exception {
        var command=new StartCalvary();
        var map=CommandContext.CAMPAIGN_MAP;
        var f=new CalvaryRegression(26,0);
        check(command.runCommand("",CommandContext.COMBAT_MISSION)==CommandResult.WRONG_CONTEXT,"Campaign only");
        check(command.runCommand("extra",map)==CommandResult.BAD_SYNTAX,"No arguments");
        f.flags.remove(MenelausTrial.FINAL_DEBRIEF_COMPLETE);
        check(command.runCommand("",map)==CommandResult.ERROR && f.created==0,"Respect Superior unlock");
        f.flags.add(MenelausTrial.FINAL_DEBRIEF_COMPLETE);
        CalvaryDiscovery.locationChanged(f.current,true);
        check(command.runCommand("",map)==CommandResult.SUCCESS,"Start with zero visits");
        check(command.runCommand("",map)==CommandResult.SUCCESS,"Repeated command");
        check(!CalvaryDiscovery.qualified(f.worlds,f.hyper),"Exploration history preserved");
        f.checkTravel();
        check(command.runCommand("",map)==CommandResult.SUCCESS && f.created==1 && f.intel.size()==1,
                "Completed discovery stays completed");
        var csv=java.nio.file.Files.readAllLines(java.nio.file.Path.of("data/console/commands.csv"));
        check(csv.stream().filter(line->line.startsWith("StartCalvary,"+StartCalvary.class.getName()+",")).count()==1,
                "Console registration");
    }

    private void checkHail(boolean transponder) throws Exception {
        var rules=new IthacaPrototypeRewardRegression.Fixture();
        rules.install();
        var f=rules.base;
        f.global.set("$transponderOn",transponder);
        f.scope.put(MemKeys.FACTION,new Memory());
        f.scope.get(MemKeys.FACTION).set("$id",Factions.OMEGA);
        f.scope.remove(MemKeys.ENTITY);
        f.scope.put(MemKeys.LOCAL,patrolMemory);
        var dialog=mock(InteractionDialogAPI.class,(n,a)->switch(n) {
            case "getInteractionTarget" -> patrol;
            case "getOptionPanel" -> f.dialog.getOptionPanel();
            case "getTextPanel" -> f.dialog.getTextPanel();
            case "getVisualPanel" -> f.dialog.getVisualPanel();
            default -> null;
        });
        check(FireBest.fire(null,dialog,f.scope,"BeginFleetEncounter") && patrolMemory.getBoolean("$hailing"),
                "Ish requests a comm link");
        patrolMemory.unset("$hailing");
        f.history.clear(); // The standard hail notification precedes Ish's actual transmission.
        f.scope.put(MemKeys.LOCAL,f.local);
        f.scope.put(MemKeys.ENTITY,patrolMemory);
        check(FireBest.fire(null,dialog,f.scope,"OpenCommLink")
                && f.history.equals(List.of("\u00a0\n\n\n\"leave\"\n\n\n\u00a0"))
                && f.options.equals(Map.of("cutCommLink","Cut the comm link.")),
                "Only the Omega transmission and disconnect option, transponder="+transponder);
        check(patrolMemory.getBoolean(MemFlags.MEMORY_KEY_IGNORE_PLAYER_COMMS)
                && !FireBest.fire(null,dialog,f.scope,"OpenCommLink"),"Further comm attempts get vanilla static");
        f.scope.put(MemKeys.ENTITY,new Memory());
        check(!FireBest.fire(null,dialog,f.scope,"OpenCommLink"),"Other Omega fleets keep their own hails");
    }

    private static void checkDialogue(String first, String second) throws Exception {
        var rules=new IthacaPrototypeRewardRegression.Fixture();
        rules.install();
        var f=rules.base;
        f.scope.remove(MemKeys.ENTITY);
        f.global.set(CalvaryDiscovery.SCENE_PENDING,true);
        String prefix="chief_navigator_calvary_";
        check(FireBest.fire(null,f.dialog,f.scope,CalvaryDiscovery.SCENE_TRIGGER)
                && f.displayed==f.sinni && f.options.keySet().equals(Set.of(prefix+"hidden",prefix+"new")),
                "Sinni opens with both questions");
        f.choose(prefix+first);
        check(f.options.keySet().equals(Set.of(prefix+second)),"Only the unanswered question remains");
        f.choose(prefix+second);
        check(f.options.equals(Map.of(prefix+"unknown","\"Then what are we looking at?\"")),"Both answers required");
        f.choose(prefix+"unknown");
        check(f.options.equals(Map.of(prefix+"course","\"Can you get us there?\""))
                && f.global.getBoolean(CalvaryDiscovery.SCENE_PENDING)
                && !String.join("\n",f.history).contains("Quest unlocked"),"Hold the unlock until the last reply");
        f.choose(prefix+"course");
        String line="[Quest unlocked: CALVARY]";
        check(f.history.get(f.history.size()-1).endsWith("\"Let's go, Captain.\"\n\n"+line)
                && Arrays.equals(f.textHighlights,new String[]{line}) && !f.global.contains(CalvaryDiscovery.SCENE_PENDING)
                && f.options.equals(Map.of(prefix+"end","Continue.")),"Highlighted unlock after Sinni's last words");
        f.choose(prefix+"end");
        check(f.dismissals==1 && !FireBest.fire(null,f.dialog,f.scope,CalvaryDiscovery.SCENE_TRIGGER),"Close once");
    }

    public static void main(String[] args) throws Exception {
        checkConsole();
        var art=ImageIO.read(new File(CalvaryDiscovery.BACKGROUND));
        check(art.getWidth()==2048 && art.getHeight()==2048 && !art.getColorModel().hasAlpha(),"Opaque stock size");
        for (int size=0;size<=36;size++) {
            int needed=(3*size+3)/4;
            var f=new CalvaryRegression(size,Math.max(0,needed-1));
            check(!CalvaryDiscovery.qualified(f.worlds,f.hyper),"Early reveal at size "+size);
            if (size>0) check(CalvaryDiscovery.qualified(f.worlds,f.worlds.get(2+needed)),"Arrival at "+needed);
        }
        var f=new CalvaryRegression(26,19);
        boolean debug=DebugFlags.ALLOW_VIEW_UNEXPLORED_SYSTEM_MAP;
        try {
            DebugFlags.ALLOW_VIEW_UNEXPLORED_SYSTEM_MAP=true;
            check(!CalvaryDiscovery.qualified(f.worlds,f.hyper),"Map access is not a visit");
            check(CalvaryDiscovery.qualified(f.worlds,f.worlds.get(22)),"Dev mode still counts visits");
        } finally {
            DebugFlags.ALLOW_VIEW_UNEXPLORED_SYSTEM_MAP=debug;
        }
        f.runEvent();
        check(f.created==0 && f.intel.isEmpty() && f.jumps.isEmpty(),"Hidden below 75 percent");
        f.current=f.worlds.get(22);
        CalvaryDiscovery.locationChanged(f.current,false);
        CalvaryDiscovery.locationChanged(f.current,false);
        check(f.pending.size()==1 && !f.pending.get(0).runWhilePaused(),"Defer until after transfer");
        f.runEvent();
        f.checkTravel();
        f.wrecks.remove(ID+"_wreck_scarab_1");
        var surviving=new LinkedHashMap<>(f.wrecks);
        f.flags.remove("$chief_navigator_calvary_wreck_ring_v1");
        for (var wreck:surviving.values()) wreck.setFixedLocation(1900f,1700f);
        f.runEvent();
        check(f.wrecks.size()==5 && surviving.entrySet().stream().allMatch(e->
                f.wrecks.get(e.getKey())==e.getValue() && e.getValue().getLocation().length()<520f),
                "Relocate the surviving derelicts in place without replacing recovered ships");
        f.wrecks.clear();
        f.runEvent();
        check(f.wrecks.isEmpty(),"Salvaged wrecks stay gone");
        f.checkDrop();
        check(f.wrecks.isEmpty(),"Defeating the Facet does not refill the field");
        f.flags.remove("$chief_navigator_calvary_wrecks_v1"); // Save from before the wreck field.
        f.flags.remove("$chief_navigator_calvary_wreck_ring_v1");
        f.runEvent(); f.runEvent();
        f.checkWrecks();
        check(f.formations==1 && f.drops==1,"Older victories get the field without a rematch");
        var old=new CalvaryRegression(24,18);
        old.runEvent(); old.checkTravel();
        var savedFlagship=old.flagship;
        old.orbit=null; old.order=FleetAssignment.DEFEND_LOCATION;
        old.fleetPosition.set(4000,1500);
        old.pursuit=Global.getSector().getPlayerFleet();
        old.movementDisabled=false;
        old.patrolMemory=new Memory();
        old.patrolMemory.set(MemFlags.MEMORY_KEY_MAKE_HOSTILE,true);
        old.patrolMemory.set(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE,true);
        old.patrolMemory.set(MemFlags.MEMORY_KEY_PURSUE_PLAYER,true);
        old.patrolMemory.set(MemFlags.FLEET_PATROL_DISTANCE,300f);
        old.activeBattle=mock(BattleAPI.class,(n,a)->null);
        old.runEvent();
        check(old.orbit==null && old.pursuit!=null,"Leave ongoing combat alone");
        old.activeBattle=null;
        old.runEvent();
        old.checkOrbit();
        check(old.flagship==savedFlagship && old.roster.size()==3,"Restore existing patrol without replacing ships");
        old.sleeper=null; old.sleeperValues.clear(); old.sleeperTags.clear(); old.defended=old.center;
        old.order=FleetAssignment.DEFEND_LOCATION;
        var original=old.patrol;
        old.runEvent(); old.runEvent();
        old.checkSleeper(false);
        old.checkOrbit();
        check(old.patrol==original && old.formations==1 && old.defended==old.sleeper,
                "Older patrol defends the new Cryosleeper in place");
        old.flags.remove("$chief_navigator_calvary_facet_id");
        old.roster.clear(); old.formations=0; old.patrol=null;
        old.runEvent(); old.runEvent();
        check(old.formations==1 && old.roster.size()==3,"Existing Calvary gets one fleet on load");
        var collision=new CalvaryRegression(25,25);
        collision.worlds.add(collision.world(ID,false,false));
        collision.runEvent();
        check(collision.created==0 && collision.jumps.isEmpty(),"Preserve a claimed system ID");
        var locked=new CalvaryRegression(24,24);
        locked.flags.remove(MenelausTrial.FINAL_DEBRIEF_COMPLETE);
        locked.runEvent();
        check(locked.created==0,"Superior still locked");
        float smallest=Float.MAX_VALUE;
        for(int i=0;i<250;i++){
            var points=new ArrayList<Vector2f>();
            for(var plan:OrionFrontier.layout("Calvary-"+i,List.of())) points.add(new Vector2f(plan.x(),plan.y()));
            var p=CalvaryDiscovery.southwestOffset(points);
            check(p.x< -21200 && p.y< -15350 && OrionFrontier.insideFrontier((int)p.x,(int)p.y),"Outside southwest");
            for(var other:points) smallest=Math.min(smallest,Vector2f.sub(p,other,null).length());
        }
        check(smallest>=3000,"Crowded placement "+smallest);
        IthacaPrototypeRewardRegression.initializeNativeRules();
        var fresh=new CalvaryRegression(24,18);
        fresh.runEvent();
        fresh.checkHail(false);
        old.checkHail(true);
        checkDialogue("hidden","new");
        checkDialogue("new","hidden");
        System.out.println("Calvary passed with both discovery paths, guarded Cryosleeper, existing saves, one-time drop, travel, Intel and 250 layouts (minimum separation "+smallest+")");
    }
}
