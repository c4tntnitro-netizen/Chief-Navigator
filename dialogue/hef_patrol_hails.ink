// Authoring mirror for the HEF patrol and salvage crew encounters (user-written, December 16, 2026).
// Neutral patrols and ordinary crews demand stores unless the player is running dark
// with at least twice their effective strength. The warning costs 1 HEF reputation
// for compliance or 2 for refusal. Avici and Anatolia crews flee until intercepted.
// Stronger and weaker refer to the player.
// CN-068 Both friendly greetings are suspended. Giving stores grants no reputation.
=== Friendly ===
“Man, are we glad to see you.” The patrol captain frowns a bit. “Keep your transponder on. We thought you were one of those machines.”
* [Turn the transponder on and comply.]
* [Refuse and cut the comm link.]

=== Friendly2 ===
“Stars below.” The patrol captain sighs a bit. “You scared us, damn it. Thought you might be that damn tumor ship. Turn your damn transponder on.”
* [Turn the transponder on and comply.]
* [Refuse and cut the comm link.]

=== NeutralStronger ===
“Shit. It's you.”

The patrol captain glances at something off-screen.

“Look, Captain, I've got to read you something. Voss'll flay me alive if I don't.”

The officer clears their throat.

“'Unidentified fleet. You are operating in Domain territory with your transponder disabled. Failure to identify yourself may result in fines, imprisonment or the application of military sanctions.'”

The captain breathes out.

“There. You've been notified.”
* [Turn the transponder on and comply.]
* [Refuse and cut the comm link.]

=== NeutralWeaker ===
“Well. Looks like we got lucky.”

The patrol captain smiles.

“'Unidentified fleet. You are suspected of operating with stolen Domain fuel and supplies. Turn over your stores now for inspection purposes.'”

The captain calls out to someone off-screen. “Looks like we're making our salvage quotas today, boys.”
* [Try to hide as many supplies as you can (-75% fuel, -25% supplies).]
* [Try to hide as much fuel as you can (-75% supplies, -25% fuel).]
* [Turn over all your supplies and fuel.]
* [Save as much as you can (-25% supplies, -25% fuel).]
* [Refuse and cut the comm link.]

=== IdentifiedWeaker ===
“Well. Looks like we got lucky.”

The patrol captain smiles.

“'Captain. You are suspected of operating with stolen Domain fuel and supplies. Turn over your stores now for inspection purposes.'”

The captain calls out to someone off-screen. “Looks like we're making our salvage quotas today, boys.”
* [Try to hide as many supplies as you can (-75% fuel, -25% supplies).]
* [Try to hide as much fuel as you can (-75% supplies, -25% fuel).]
* [Turn over all your supplies and fuel.]
* [Save as much as you can (-25% supplies, -25% fuel).]
* [Refuse and cut the comm link.]

=== HostileStronger ===
“Oh Ludd in hell.” The patrol captain gulps. “Look, just... let us go. Please. We didn't see anything.”
* [Move to engage.]
* [Move to disengage.]

=== HostileWeaker ===
“Well, well. Big boss has been looking for you.”

The patrol captain turns to their tactical officer.

“Get central on the line. They'll want to hear about this.”

The captain turns back to you.

“Power down your weapons, rebel. We're taking you in.”
* [Prepare for battle.]
* [Attempt to disengage.]

=== DesperateWeaker ===
“Salvage. Salvage! We'll make our quotas! We'll make our quotas. We can leave this place! We can leave this place. We can live! I can live! I can live.”

The HEF captain's eyes move feverishly between the comm pickup and something to its immediate left, presumably the results of a cargo scan of your fleet.

Behind the captain, a number of equally disheveled officers have risen from their stations to get a look at the object of their superior's jubilation.

“I will live.”

The captain brings a trembling hand down upon the command console. Sinni reports a change in the disposition of the Hegemony vessels.
* [Prepare for battle.]
* [Attempt to disengage.]

=== DesperateStronger ===
“You! Please. You don't know. You don't know what this place is like.”

The captain of the Hegemony salvage fleet has evidently been having a rough go of it. $HeOrShe is hunched over, $hisOrHer arms huddled against $hisOrHer chest. The bridge is conspicuously empty. Where are all their men?

“Please. Please give us supplies. Just enough. I don't want to be here anymore. I can't be sent here anymore.”

“I'msorryadmiral--I'lldobetter--Pleasesaveme.”

* [Give them supplies (-100 supplies, -100 fuel).] -> Give
* [“What are these quotas?”] -> Quotas
* [Move to engage.]
* [Attempt to disengage.]

=== Quotas ===
“Our salvage quotas. We all get an area and a quota. But they know there's nothing here. Except for... for those THINGS.”

“I... spoke out against Voss.” The officer hangs $hisOrHer head. “The next salvage assignment, my fleet was sent here. I killed us all.”

“Please. Please please please.” The officer raises $hisOrHer head. “I can't go back without something. No one's ever come back from this place twice.”

* [Give them supplies (-100 supplies, -100 fuel).] -> Give
* [Move to engage.]
* [Attempt to disengage.]

=== Give ===
“Thank you.”
