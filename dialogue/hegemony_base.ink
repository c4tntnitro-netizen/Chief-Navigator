// Authoring and proofreading mirror for the Hegemony Expeditionary Forward Base
// and the seeded Expeditionary Patrols in Alpha Odyssey.
// Runtime prose and options: data/campaign/rules.csv
//   ChiefNavigatorHegemonyBase*    the occupied base (after the HEF arrives)
//   ChiefNavigatorHegemonyPatrol*  patrol hail and demand
// Battle: HegemonyBaseInteraction.java (vanilla defender-fleet pattern).
// Passage: ChiefNavigatorHegemonyCMD grantPassage (fourteen days).

VAR war_points = 0
VAR repairing = false
VAR can_finish = false
VAR stood_down = false
VAR base_access = false
VAR can_repair = false
VAR expedition_hostile = false
VAR passage_active = false
VAR has_supplies_and_fuel = true

=== base ===
{
    - repairing:
        -> palatine_repairs
    - stood_down && base_access:
        -> stood_down_dock
    - stood_down:
        -> stood_down
    - expedition_hostile:
        -> base_hostile
    - passage_active:
        -> base_grace
    - else:
        -> hef_palatine_approach
}

=== stood_down ===
The batteries are trained away from the shipping lanes. The duty officer waves your fleet through.
* {war_points >= 100} [Engage the star fortress.] -> base_engage
* [Leave.] -> END

=== stood_down_dock ===
The duty officer recognizes your transponder and lights a docking berth.
* [Use the docks.] -> END
* {can_repair} [Repair your ships with your own supplies.] -> END
* {war_points >= 100} [Engage the star fortress.] -> base_engage
* [Leave.] -> END

=== base_hostile ===
A Hegemony star fortress dominates the orbit and prevents any hostile action unless it is dealt with.
* {war_points >= 100} [Engage the star fortress.] -> base_engage
* [Leave.] -> END

=== base_grace ===
The duty officer checks the contribution certificate in your transponder and waves your fleet through the cordon.
* {war_points >= 100} [Engage the star fortress.] -> base_engage
* [Leave.] -> END

=== hef_palatine_approach ===

The 5th Expeditionary Fleet has been busy.

The approaches to Battlestation Palatine are positively congested with shipping. Tankers and freighters await their turn at the station's replenishment gantries, while a little industry of tugs, cargo lighters and personnel shuttles goes about the business of keeping the Fifth Expeditionary Fleet in fighting trim. One wonders where they managed to dig up all this salvage from this dead sector.

A considerable portion of this traffic appears to be devoted to the dismantling of ships.

Your comms officer receives a hail from the station.

* [Accept.] -> hef_palatine_requisition

=== hef_palatine_requisition ===

A young man in the uniform of the Hegemony Naval Supply Service appears on your screen. There is a very large cup of some kind of strange tea in his immediate foreground.

"Welcome to Cambra Palatine, merc. Temporary operating base of the Domain Navy."

He consults something off-screen.

"No monthly quota?"

A remarkably detailed assessment of the contents of your cargo holds arrives on your TriPad.

"Well, let's fix that."

// The transfer is disabled when short of cargo. Tooltip "Requires 60 supplies and 120 fuel."
* {has_supplies_and_fuel} [Transfer 60 supplies and 120 fuel for 14 days of safe passage.] -> hef_palatine_paid
* {war_points >= 100} [Engage the star fortress.] -> base_engage
* {war_points < 100} [Leave.] -> END

=== hef_palatine_paid ===

The transfer of materiel proceeds with the efficiency of an operation which has benefited from a great deal of practice.

Your quartermaster receives an itemized receipt. Comms end abruptly.

// The game shows both commodity losses here and grants fourteen days of passage.
* [Continue.] -> END

=== base_engage ===
// Vanilla fleet battle against the Star Fortress ("Engage the star fortress").
// On victory, check the state of Palatine.
{repairing: -> palatine_repairs}
-> base_destroyed

=== palatine_repairs ===
The star fortress has suffered extensive damage and is not currently combat-capable.
* {can_finish} [Destroy Palatine while repairs are underway.] -> base_destroyed
* [Leave.] -> END

=== base_destroyed ===
// The explosion removes the station permanently.
Palatine breaks apart over Old Milix. Report the destruction of the station to the base commander at FOB Ithaca.
* [Leave.] -> END

// Patrol hails are in hef_patrol_hails.ink.
