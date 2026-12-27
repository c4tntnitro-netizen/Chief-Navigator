// TroyAnchorageSiege and TroyBeaconInteraction. Disarming the approach leaves storage locked.
// Both offers use the same five highest-DP stored ships. Only successful paid transfers raise the price.
VAR trap_cr = "20%"
VAR fleet_dp = 0
VAR dp_limit = 50
VAR isa_can_retrieve = false
VAR has_stored_ships = true
VAR price = 1

=== anchorage_trap ===
Mines laid by Commodore Muratani Avi's Task Force Peregrinus go off along the anchorage approach.

Every ship in your fleet loses {trap_cr} combat readiness.
* [Continue.] -> anchorage_hub

=== anchorage_hub ===
The minefield cuts you off from the ships and cargo at Troy. Use the warning beacon to retrieve individual ships. Full access returns when the war ends.

Expedition fleet: {fleet_dp} / {dp_limit} deployment points.
// Access ship and cargo storage. (disabled)
* [Ask Sinni for advice about preparing the expedition.] -> END
* [Leave.] -> END

=== beacon ===
A Hegemony warning beacon repeats on a loop. The approaches to the anchorage are mined by order of Commodore Muratani Avi, Task Force Peregrinus.

Your navigator marks the mines. A tug can bring one ship out at a time. Each paid retrieval doubles the next price.
-> beacon_options

=== beacon_options ===
+ {has_stored_ships && isa_can_retrieve} [Ask Isa to retrieve a ship for free.] -> isa
+ {has_stored_ships && not isa_can_retrieve} [Retrieve a stored ship ({price} SP).] -> paid
+ [Leave.] -> END

=== isa ===
Isa picks out the largest ships within reach. She can bring one out for free.
-> pick

=== paid ===
The tug can reach these ships. Retrieving one costs {price} SP.
-> pick

=== pick ===
// Names, hull classes and deployment points are filled in at runtime.
// The paid choice has a confirmation dialog.
+ [<stored ship>] -> retrieved
+ [Back.] -> beacon

=== retrieved ===
{isa_can_retrieve:
    ~ isa_can_retrieve = false
- else:
    ~ price = price * 2
}
// The game prints the ship gain and refreshes the five choices.
-> beacon_options
