// Authoring and proofreading mirror for the Hegemony Expeditionary Fleet sites:
// the three Expeditionary Supply Depots in Alpha Odyssey, the Pagasae Shipyard
// over Pelias, the battlestation Cambra Peregrini beside it, and the Iolcus cryosleeper.
// Runtime prose and options: data/campaign/rules.csv
//   ChiefNavigatorHefSite           chiefNavigatorHefDepot, ...Shipyard*, ...Cambra*, ...Cryosleeper*
//   ChiefNavigatorHefSiteDestroyed  chiefNavigatorHefDepotDestroyed, ...CambraDestroyed
// Routing: TreadmillCampaignPlugin -> RuleBasedInteractionDialogPluginImpl.
// Battle: ChiefNavigatorHegemonyCMD engageSite (HefSiteDefense, vanilla $defenderFleet).

VAR site = "depot"          // depot, shipyard, cambra, cryosleeper
VAR manned = false          // $chiefNavigatorHefManned
VAR defender_defeated = false // $defenderFleetDefeated

VAR can_lure = false
VAR repairing = false
VAR can_finish = false
VAR has_codes = false
VAR war_over = false // $global.chief_navigator_hef_quest_done
VAR arrived = false

=== hef_site ===
{
    - site == "depot":
        -> depot
    - site == "cambra" && repairing:
        -> cambra_repairs
    - site == "cambra" && defender_defeated:
        -> cambra_beaten
    - site == "cambra" && can_lure:
        -> cambra_lure_offer
    - site == "cambra":
        -> cambra_manned
    - site == "shipyard" && defender_defeated:
        -> shipyard_beaten
    - site == "shipyard" && manned:
        -> shipyard_manned
    - site == "shipyard":
        -> shipyard_derelict
    - manned:
        -> hef_cryosleeper_reactivated
    - else:
        -> hef_cryosleeper_dormant
}

=== depot ===
A Hegemony orbital station dominates the orbit and prevents any hostile action unless it is dealt with.
* [Engage the orbital station.] -> engage
* [Leave.] -> END

=== shipyard_derelict ===
The Pagasae Shipyard is a skeleton of slipways and gantries strung around Pelias. Half-finished hulls hang in their cradles, cold and open to vacuum, beside the wrecks the yard was meant to repair.

Its fabrication core is intact. The power taps are sealed under a Fourteenth Battlegroup lockout.
* {war_over} [Construct ships.] -> construction
* [Send an inspection team aboard.] -> inspect
* [Leave.] -> END

=== shipyard_manned ===
Floodlights burn along every slipway. Expeditionary crews have broken the old lockout and restarted the fabrication core, and a new hull is taking shape in the forward cradle.

Tugs tow finished ships out past the graveyard toward Alpha Odyssey. Patrol transponders ring the dockyard.
* {has_codes && !war_over} [Transmit Avi's shutdown codes.] -> shutdown_yard
* {war_over} [Construct ships.] -> construction
* [Send an inspection team aboard.] -> inspect
* [Leave.] -> END

=== shipyard_beaten ===
The megashipyard’s floodlights are out. Half-built hulls hang motionless under Pagasae's sky.
* {war_over} [Construct ships.] -> construction
* [Send an inspection team aboard.] -> inspect
* [Leave.] -> END

=== cambra_manned ===
A Task Force Peregrinus battlestation dominates the orbit and prevents any hostile action unless it is dealt with.
* [Engage the battlestation and its defenders.] -> engage
* [Leave.] -> END

=== cambra_beaten ===
The battlestation has been destroyed.
* [Leave.] -> END

// The HEF operate the ship until Cambra Peregrini is permanently destroyed.
=== hef_cryosleeper_dormant ===
The cryosleeper in Pagasae turns very slowly about its long axis.

At intervals of some forty minutes the rising sun illuminates a fresh expanse of the vessel's hull, the accumulated dust of centuries lying undisturbed upon the great banks of thermal radiators.

There is very little activity aboard the ship. A miserly expenditure of power sufficient to maintain the contents of the cryogenic vaults at the requisite temperature, the occasional adjustment of a stationkeeping thruster.

And, once every six hours, the transmission of a brief report concerning the health of her passengers.

Your comms officer has managed to decipher the most recent of these.

Nothing to report.

* [Continue.] -> END

=== hef_cryosleeper_reactivated ===

The contrast with the vessel's former appearance is quite extraordinary.

Great luminous clouds of coolant and accumulated frost attend upon the awakening of the cryosleeper's long-dormant machinery. Lights come on in accommodation blocks which have known no occupants for centuries. Somewhere aboard the vessel a positively ancient automated galley has submitted a requisition for several thousand fresh eggs.

Your comms also tracks a line of shuttles incoming from Pagasae. Is this where the HEF are getting their reinforcements?

* [Track the departing shuttles.] -> scout_sleeper
* [Leave.] -> END

=== engage ===
// Vanilla fleet battle against the site's station defender.
// A win fires ChiefNavigatorHefSiteDestroyed; anything else closes the dialog.
{
    - site == "depot":
        -> depot_destroyed
    - else:
        -> cambra_outcome
}

=== depot_destroyed ===
The orbital station has been destroyed.
// Leave runs ChiefNavigatorHegemonyCMD removeDepot and leaves a debris field.
* [Leave.] -> END

=== cambra_outcome ===
{repairing: -> cambra_repairs}
-> cambra_destroyed

=== cambra_repairs ===
The battlestation has suffered extensive damage and is not currently combat-capable. The station's jump control is offline.
* {can_finish} [Destroy Cambra while repairs are underway.] -> cambra_destroyed
* [Leave.] -> END

=== shutdown_yard ===
The fabrication core accepts Avi's codes. One by one, the welding arcs go out. The megashipyard stops supplying Voss's armada.
~ defender_defeated = true
~ manned = false
* [Leave.] -> END

=== construction ===
// Highlight "Each batch" in gold.
Each batch takes 10 units of metals and 1 unit each of transplutonics and heavy machinery.
+ [Choose blueprints.] -> construction_order
+ [Transfer cargo.] -> construction
+ [Manage stored ships.] -> construction
+ [Return to the shipyard.] -> hef_site
+ [Leave.] -> END

=== construction_order ===
// The native picker returns here on selection. Cancel in the picker stays at construction.
Construction order
// The selected hulls and the material costs are shown by ChiefNavigatorShipyardCMD.
+ [Use these materials and build the ships.] -> construction_done
+ [Cancel the order.] -> construction

=== construction_done ===
The yard has finished your order. The new hulls are mothballed in storage.
+ [Collect the ships.] -> construction
+ [Return to construction.] -> construction
+ [Leave.] -> END

=== construction_failed ===
The yard could not fill this order. Check your blueprints and materials.
+ [Return to construction.] -> construction

=== cambra_destroyed ===
The battlestation has been destroyed.
// Task Force Peregrinus is defeated here ($global.chief_navigator_tfp_defeated_v1).
* [Leave.] -> END

=== inspect ===
{
    - arrived:
        -> inspect_moved
    - else:
        -> inspect_derelict
}

=== inspect_derelict ===
Your teams cross to the yard on tethers and work inward along the central spine.

They stop at a blast door with TOP SECRET stenciled across it in letters a meter high. Plasma cutters work the metal for an hour and leave it with nothing but scorch marks. The yard’s power logs run on long past the Collapse. Furnaces were lit, gantries moved and plate was cut here for decades after the last crew signed out.
* [Leave.] -> END

=== inspect_moved ===
Your teams cross to the yard on tethers and work inward along the central spine.

They stop at a blast door with TOP SECRET stenciled across it in letters a meter high. Plasma cutters work the metal for an hour and leave it with nothing but scorch marks. The yard’s power logs run on long past the Collapse. Furnaces were lit, gantries moved and plate was cut here for decades after the last crew signed out.

The largest cradle is empty. Its clamps are set for a battlecarrier the size of an Invictus dreadnought, and fresh tug scoring runs from the cradle out to open space.
* [Leave.] -> END

=== scout_sleeper ===
A shuttle lifts off with a full passenger compartment. Your sensors follow it all the way to the shipyard above Pelias.

On the return leg the shuttle carries six stretchers. The pilot requests another load of engineers.
* [Leave.] -> END

=== cambra_lure_offer ===
A Task Force Peregrinus battlestation dominates the orbit and prevents any hostile action unless it is dealt with.

Nightraptor and her escorts are in close orbit.
* [Engage the battlestation and its defenders.] -> engage
* [Fake a distress call on the far side of the station.] -> lure
* [Leave.] -> END

=== lure ===
Your comm officer transmits the call. Nightraptor and her escorts slip behind the station.

The station commander orders the garrison to hold position.
* [Engage the battlestation and its defenders.] -> engage
* [Leave.] -> END
