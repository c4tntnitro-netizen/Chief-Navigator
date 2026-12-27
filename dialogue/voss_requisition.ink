// Authoring and proofreading mirror for Oren Voss's patrol requisition.
// Runtime prose, cargo transfer, grace period, and battle routing live in
// data/campaign/rules.csv and HegemonyExpeditionInteraction.java.

VAR player_title = "Captain"
VAR player_name = "Player"
VAR asked_voluntary = false
VAR asked_robbing = false
VAR asked_confront = false

// Set from campaign state when a patrol has extorted the player
// after a voluntary contribution.
VAR extorted_after_contributing = false

// Selected percentage of current cargo holdings to transfer.
VAR pay_supplies_pct = 0
VAR pay_fuel_pct = 0
VAR grace_active = false
VAR hegemony_hostile = false
VAR hef_hostile = false
VAR outmatched = false

{
    - hef_hostile:
        -> hostile_hunt
    - hegemony_hostile:
        -> opening
    - grace_active:
        -> grace
    - else:
        -> opening
}


=== opening ===

What at first appears to be a concentration of drive signatures resolves itself into a naval expedition of considerable proportions. A procession of Hegemony warships emerges from behind the great hulks of the fleet's logistical train.

Several formations break away from the main body.

{
    - outmatched:
        Within a matter of minutes there is scarcely an optical on your bridge that does not afford a view of Hegemony shipping.
    - else:
        There follows a rather elaborate series of maneuvers on the part of the Hegemony vessels, complicated somewhat by the disposition of your own fleet.
}

"{player_title}." Sinni draws your attention to the tactical display. "The enemy is attempting an encirclement."

{ not hegemony_hostile:
    Your chief navigator seems to have dispensed with certain diplomatic considerations in her designation of the approaching fleet.
}

A priority hail bearing the seal of Hegemony Expeditionary Command arrives on the comm board.

Admiral Oren Voss has come into possession of a clean uniform since your encounter at Ithaca, though there is rather less of the admiral to fill it. The burn along his jaw has healed into an angry pink seam. A number of his officers attend to their stations amid a decidedly unmilitary arrangement of packing cases, exposed conduits and ration tins.

{
    - not hegemony_hostile:
        -> requisition
    - else:
        -> hostile_boarding
}


=== requisition ===

"You again."

The admiral is furnished with a dataslate by one of his officers.

"Pursuant to the emergency provisions of Domain Maritime Law 0081ac, I am requisitioning the fuel and ship maintenance units in your possession for the use of the Expeditionary Fleet."

Voss runs a finger down the document.

"Upon fulfillment of the requisition, your fleet will be entered into our records as a voluntary contributor to the common defense and afforded safe passage through Waypoint Troy."

Your quartermaster informs you that Expeditionary Command has already forwarded the necessary cargo transfer documents.

-> requisition_hub


=== requisition_hub ===

{ not asked_voluntary:
    + ["Voluntary? Your guns are trained on us."] -> voluntary
}
+ [Try to conceal your fuel reserves. (Transfer 75% of supplies and 15% of fuel.)] -> conceal_fuel
+ [Try to conceal your supply reserves. (Transfer 15% of supplies and 75% of fuel.)] -> conceal_supplies
{ not asked_robbing:
    + ["How has the Hegemony stooped to robbing people?"] -> robbing
}
{ extorted_after_contributing and not asked_confront:
    + ["I've contributed, but your patrols still extorted supplies from me!"] -> confront
}
+ [Refuse the requisition.] -> refuse


=== voluntary ===

~ asked_voluntary = true

A muscle beneath the admiral's left eye twitches.

"Then you appreciate the urgency of our situation."

Voss consults his dataslate once more.

"There are two means by which we will accept the materiel aboard your vessels."

He holds up two fingers.

"Voluntary contributions, or salvage."

"Make. Your. Choice."

-> requisition_hub

=== robbing ===

~ asked_robbing = true

"Watch your mouth!"

One of Voss's officers attempts an ill-timed interjection and is silenced with a furious gesture.

"You parasites have been helping yourselves to the stores of the Domain Navy here in the Orion Knot and... and you have the gall to call -us- thieves?"

"Every unit of supplies you lay claim to was produced at Domain factories. Every g-u of fuel you squander was refined at the Domain's expense."

Voss leans towards the comm pickup.

"Even the stars you fly among were fought and bled for by the collective of Humanity!"

The admiral blinks a few times and straightens in his seat, evidently having recollected something of his professional decorum.

"Consider yourself lucky. We afford you this notice, rather than seizing what is rightfully ours by force."

+ [Continue.] -> requisition_hub

=== refuse ===

"Refusal?"

The admiral repeats the word with some incredulity.

"Have I given you the impression that the provisioning of this expedition is a matter upon which you are entitled to exercise your discretion?"

Voss turns to his aide.

"Inform our salvage officers that they may have an assignment shortly."

+ [Try to conceal your fuel reserves. (Transfer 75% of supplies and 15% of fuel.)] -> conceal_fuel
+ [Try to conceal your supply reserves. (Transfer 15% of supplies and 75% of fuel.)] -> conceal_supplies
+ ["We don't have what you're demanding."] -> cannot_pay
+ ["Then come and take them. Battle stations!"] -> hostile_defiance

=== cannot_pay ===

"Is that so?"

Voss exchanges a few words with one of his officers.

"I've often found smugglers to be remarkably poor accountants where their obligations to the Hegemony are concerned."

He turns back to the comm pickup.

"My supply officers will conduct their own assessment of your inventory. Power down your weapons and prepare to receive boarding parties."

+ [Submit to the inspection.] -> forced_requisition
+ ["You're not setting foot aboard my ships."] -> hostile_defiance


=== forced_requisition ===

A considerable number of Hegemony auxiliary craft make their way towards your fleet. The ensuing inspection is conducted by naval supply officers under the supervision of armed marines.

Your quartermaster furnishes you with a running account of the proceedings. The Hegemony officers appear to have taken a rather expansive interpretation of what constitutes surplus materiel, going so far as to requisition maintenance supplies already allocated to individual vessels.

Your engineering officers are rather less pleased by the indiscriminate shutdown of shipboard systems demanded by the Hegemony boarding parties.

Some hours later, the last of the Hegemony personnel depart your vessels. Voss appears on the comm feed.

"See to it that your inventory is in better order the next time we meet."

The admiral terminates the connection. Your quartermaster forwards the amended inventory figures. They make for rather unpleasant reading.

// Runtime effects:
// - Independently requisition a random 50–100% of the player's supplies.
// - Independently requisition a random 50–100% of the player's fuel.
// - Apply randomized CR penalties to individual ships in the player's fleet.
// - Prevent the same patrol from immediately repeating the interception;
//   forced requisition does not grant the fourteen-day voluntary grace period.

+ [Continue.] -> END


=== conceal_fuel ===

~ pay_supplies_pct = 75
~ pay_fuel_pct = 15
-> paid


=== conceal_supplies ===

~ pay_supplies_pct = 15
~ pay_fuel_pct = 75
-> paid


=== paid ===

Under the supervision of a considerable number of Hegemony warships, your quartermaster oversees the transfer of fuel and supplies to the Expeditionary Fleet. The inventory figures furnished to the Hegemony supply officers bear only a passing resemblance to those in your own records.

Fortunately, the discrepancies escape their attention.

The admiral is in attendance on the comm channel for the duration of the procedure.

"Your contribution has been entered as voluntary. Expeditionary Command will recognize your fleet as a participant in the common defense for fourteen days."

The connection is terminated.

Presently the Hegemony vessels make way for your fleet. Among the documents forwarded to you by your quartermaster is a certificate of appreciation, issued in the name of the people of the Domain of Man.

// Runtime:
// - Deduct pay_supplies_pct and pay_fuel_pct percent of current supplies and fuel, respectively.
// - Grant fourteen days of safe passage.

+ [Continue.] -> END


=== grace ===

The approaching Hegemony vessels begin to close upon your fleet before your comms officer furnishes them with documentary evidence of your recent generosity.

Admiral Voss appears on the comm feed.

"Your contribution is still current."

He consults something off-screen.

"See to it that it remains so."

{ extorted_after_contributing and not asked_confront:
    -> grace_questions
}
-> grace_departure


=== grace_questions ===

+ ["I've contributed, but your patrols still extorted supplies from me!"] -> confront
+ [Say nothing.] -> grace_departure


=== grace_departure ===

The Hegemony vessels resume their original course.

+ [Continue.] -> END


=== confront ===

~ asked_confront = true

"Extorted?"

Voss huffs, an incredulous look on his face.

"If my officers found you in possession of additional Domain materiel, then I commend them for recovering it."

The admiral sets down his dataslate.

"The stores here in the Orion Knot were laid down by the Domain Navy. You are here as an unwanted guest, helping yourself to what is rightfully ours. Remember that."

{ grace_active:
    -> grace_departure
}
-> requisition_hub


=== hostile_boarding ===

"You. There you are."

The admiral sets aside his dataslate and affords you his undivided attention. He exchanges a few words with one of his officers.

"Power down your weapons and prepare to receive boarding parties. You have one chance."

+ ["Why are you attacking us? We mean no harm!"] -> hostile_appeal
+ ["This is an unlawful boarding, Admiral, and you know it."] -> hostile_law
+ ["Sure, we'll power down our weapons. Come and find out."] -> hostile_defiance


=== hostile_appeal ===

"Are you an idiot? Why are we attacking you? Your face is plastered across every Hegemony bounty board and identification sheet. HEGINT has an entire section assigned to tracking your activities."

Voss drums his fingers upon the arm of his command chair.

"Tell you what, terrorist. Under Domain law, your men will be taken prisoner, and you'll be given a fair and summary trial."

Out of the corner of your eye you see that Sinni has turned her attention from the tactical display to you.

She catches your eye and shakes her head.

+ ["Fine! To the death!"] -> hostile_final
+ [Say nothing.] -> hostile_final


=== hostile_law ===

For a moment the admiral appears rather taken aback.

Then, to your considerable surprise, he laughs.

"You're right, rebel."

Voss leans forwards in his chair.

"What court do you propose to take up your grievances with? To whom do you intend to appeal?"

He gestures towards something beyond the confines of the comm feed, presumably one of the bridge opticals.

"There is no law here but ordnance. No god but strength. No gospel but gunpowder."

+ ["You've come all this way to settle a personal vendetta?"] -> hostile_law_2
+ ["You trying to kill me with your poetry?"] -> hostile_poetry


=== hostile_law_2 ===

"I couldn't have asked for a better place."

-> hostile_execution


=== hostile_poetry ===

Voss's amusement evaporates.

"You'll have little occasion to appreciate it."

-> hostile_execution


=== hostile_execution ===

Voss settles back into his chair.

"We are going to kill you now."

The admiral turns to his officers.

"No quarter."

By the time Voss turns his attention back to the pickup, the various officers about his person are considerably occupied.

"All that will be left of your fleet is a line in a paragraph in a report."

The admiral terminates the connection.

-> hostile_final


=== hostile_defiance ===

Voss regards you for a few moments before breaking into a rather unpleasant smile.

"Very well. Come, {player_title} {player_name}. Let's test your mettle."

The admiral disappears from the comm feed.

Sinni, who has been following the proceedings with rather more interest in the disposition of the Hegemony vessels than the pronouncements of their commanding officer, looks up from her console.

"{player_title}. They're coming."

+ [Prepare for battle.] -> battle


=== hostile_final ===

The Hegemony vessels begin to close upon your fleet. A number of your officers are requesting instructions.

There are no further communications from the admiral.

+ [Prepare for battle.] -> battle


// HEF-specific reputation below zero.

=== hostile_hunt ===

"{player_title}."

Sinni's attention is fixed upon the tactical display.

"They've locked weapons."

The entirety of the Hegemony formation is coming about. At its center is a drive signature with which your sensor operators have become rather familiar.

A priority hail from Expeditionary Command.

"You."

Whatever else the admiral might have to say to you, he elects to convey through his fleet's guns.

+ ["Battle stations!"] -> battle


=== battle ===

-> END
