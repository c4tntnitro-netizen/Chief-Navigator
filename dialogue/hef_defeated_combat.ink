// ========================================
// DEFEAT OF THE HEGEMONY EXPEDITIONARY FLEET
// ========================================
// Runtime: ChiefNavigatorHefDefeatedCombat in data/campaign/rules.csv.
// IsaRecruited uses Hall of Triumph's officer grant. AviRecruitable uses
// the same check as the recruitment option at FOB Ithaca.

VAR VossArrested = false
VAR IsaRecruited = false
VAR AviRecruitable = false
VAR CountryHomeRogue = false

-> hef_defeated_combat

=== hef_defeated_combat ===

The fighting is over.

The proud Fifth Expeditionary Fleet of the mighty Hegemony is well and truly scattered to the cosmic winds.

Here and there, amid the innumerable fragments of wreckage tumbling bright and dark before your bridge opticals, the distant flare of a drive marks the departure of another Hegemony vessel. Your sensor operators have some difficulty distinguishing the signatures of the fleeing warships from those of the various auxiliary craft come to collect their survivors.

There remain a few concentrations of HEF shipping of some consequence. For the first time in a considerable while, however, a measure of peace has returned to the Orion Knot.

Your salvage crews have their work cut out for them.

{not CountryHomeRogue:
    Of particular interest is the enormous automated dreadnought which Admiral Voss saw fit to reactivate. {IsaRecruited:Isa|Your chief engineer} insists that the vessel is recoverable.

    Whether it ought to be recovered is another question entirely.

    A preliminary survey of the vessel's internal arrangements has turned up a number of mechanisms unpleasantly familiar to those of your engineering staff who have had occasion to examine the wreckage of the Threat. Several are integral to the very construction of the hull.

    Of rather greater interest are the contents of the dreadnought's capacious magazines. Hundreds of thousands of little machines, each furnished with the means of locomotion, a rudimentary sensor apparatus and very little else that your engineers can make heads or tails of.

    You have had occasion to observe the employment of these devices in battle. The great, seething masses of the Threat's swarms, upon contact with a comparatively insignificant scattering of the little machines, would abruptly turn upon their parent vessels.

    One more matter for which the Strategos will have to account when you return to FOB Ithaca.
}

* [Admiral Voss -- Fate.] -> hef_voss_fate

=== hef_voss_fate ===

{VossArrested:
    Your marines find Admiral Voss on the bridge of his flagship. He surrenders his sidearm and orders his crew to stand down.
    -> hef_voss_custody
}

There is very little left of the admiral's flagship.

Your tactical officers have been reviewing the telemetry of the engagement. The old Fourteenth Battlegroup Legion had sustained considerable damage in the fighting, little of it critical. The succession of catastrophic internal explosions which tore the vessel apart appears to have been initiated from her own bridge.

Evidently one of Admiral Oren Voss's last acts in this world was to order the scuttling of his flagship. Presumably the veteran officer thought to deny his ship to the enemies of the Domain.

One wonders how many of those enemies were of the admiral's own making.

For all the sacrifices Voss demanded of the men and women under his command - and they were many - it must be said that when the time came, he went down with his ship.

-> hef_voss_custody

=== hef_voss_custody ===
* [What about Commodore Muratani?] -> hef_avi_fate

=== hef_avi_fate ===

The Silent Raptor presents something of a curiosity. Considering the extraordinary expenditure of ordnance required to bring the vessel to a halt, Commodore Muratani's much-modified Eagle is in remarkably good condition.

Your boarding parties find the commodore and a handful of her officers in the armored confines of the ship's combat information center, awaiting their arrival.

There is a brief exchange of pleasantries, quite unsolicited on the part of your marines, before the Hegemony officers surrender their sidearms and accompany your men off the ship.

A still from the helmet feed of one of your marines is appended to the report.

There is the familiar white eye upon a field of navy blue. Beneath it, the lower half of a very familiar face.

{
    - AviRecruitable:
        If anything, she seems rather amused. // Highlight green.
    - else:
        If anything, she seems rather resigned. // Highlight red.
}

* [Continue.] -> END
