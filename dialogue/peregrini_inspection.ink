// Task Force Peregrinus patrols in Alpha Odyssey and Pagasae.
// Runtime rules: chiefNavigatorPeregriniInspect* in data/campaign/rules.csv.
// PeregriniInspections handles the hail, inspection damage and refusal.
// A transfer grants the usual HEF passage. The inspection cooldown covers both systems.

-> tfp_patrol_hail

=== tfp_patrol_hail ===

A Hegemony patrol with curious black and navy livery has taken up station some distance astern of your fleet.

Your sensor officer is at a loss to explain just how long it's been there.

"This is Task Force Peregrinus. Captain, would you be so good as to bring your fleet to a halt?"

* ["What do you want?"] -> tfp_patrol_inspection


=== tfp_patrol_inspection ===

"Hello, little explorer. We'd like to see what you have today. You know how it is."

The officer smiles.

"Commodore's orders."

* [Submit to the inspection.] -> tfp_patrol_salvage
* [Attempt to avoid inspection.] -> tfp_patrol_avoidance


=== tfp_patrol_salvage ===

// The first three options show this tooltip and run the inspection.
// The boarding party may damage your ships during the inspection.
* [Try to hide as many supplies as you can (-85% fuel, -35% supplies).] -> tfp_patrol_compliance
* [Try to hide as much fuel as you can (-85% supplies, -35% fuel).] -> tfp_patrol_compliance
* [Turn over all your supplies and fuel.] -> tfp_patrol_compliance
* [Hide as much as you can and prevent ship damage (-35% supplies, -35% fuel).] -> tfp_patrol_compliance // 1 story point, prevents ship damage
+ [Attempt to avoid inspection.] -> tfp_patrol_avoidance


=== tfp_patrol_avoidance ===

// Refusing costs reputation and starts a fight.
* [Refuse and cut the comm link.] -> END
+ [Submit to the inspection.] -> tfp_patrol_salvage


=== tfp_patrol_compliance ===

The inspection is conducted by a small party of Hegemony naval personnel who display a most unprofessional lack of interest in the contents of your cargo holds. And yet, they seem to have an unnerving ability to suss out even the most furtive of hiding places where your crew have stashed your fleet's fuel and supplies.

Your ship's navigational records, additionally, are subjected to a painstaking examination.

One of the officers asks after Sinni by name. Presently your visitors take their leave.

"Much obliged, Captain."

* [Continue.] -> END
