// Combat lines in rules.csv under ChiefNavigatorVossChatter.
// ========================================
// VOSS COMBAT CHATTER
// ========================================

VAR voss_epithet = "coward"

=== voss_intro ===
{shuffle:
- "Commodore Muratani. Prepare pursuit solutions. Deny them their retreat."
- "This is Raesvelg Defense Actual. Allied forces, prepare for individual mustering assignments. Regroup and form up around our fleet."
- "This is Voss. Bring your ships through my line."
- "To the ships of the Expeditionary Fleet still engaged. Look astern."
- "Stand aside, conscripts. Open ranks for the veterans and let them through."
}

-> END

=== voss_combat ===

{shuffle:
- "I know you can hear me, {voss_epithet}. Stand and die."
- "All formations, prosecute the enemy."
- "You stand against the Domain."
- "You will not leave this system alive."
- "We have not come this far to be denied by a mere mercenary."
- "Crush these vermin!"
- "Guide on my flagship."
- "Close up, damn you! I could sail a fleet through that interval!"
- "All batteries that can bear. Engage the enemy flagship."
- "Captains, you have your orders. No surrender. No quarter."
- "Helm, take us closer. I want to see that {voss_epithet}'s flagship burn."
- "Show me what passes for helmsmanship, {voss_epithet}."
- "Quiet on the bridge. Let me hear my gunnery officers."
- "Fire by divisions. Rolling strikes."
- "Good. Hold that range and break their spines."
- "My compliments to your navigator, {voss_epithet}. Have her see your remains home."
}

-> END

// Voss losing the engagement

=== voss_desperation ===

{shuffle:
- "Belay that order! No retreat!"
- "Who authorized that withdrawal?! I'll have him shot!"
- "Get those ships back in formation!"
- "Muratani! Where the hell are my reinforcements?!"
- "We broke Tri-Tachyon at Raesvelg! And you would run from mercenaries?!"
- "Arrest that captain! Have commissars assume command."
- "I will remember every last one of you cowards!"
- "Damn you, {voss_epithet}. Damn you!"
}

-> END

// ========================================
// BATTLESTATION PALATINE
// ========================================

=== voss_palatine ===

"Fight to the death! For humanity!"

-> END

// Palatine destroyed. Once only.

=== voss_palatine_lost ===
"Palatine Station Command, damage report!"

"...Palatine?!"

"Damn you! Answer me!"

"You fucking terrorist! What have you done?!"

-> END

// ========================================
// COUNTRY HOME
// ========================================

=== voss_country_home ===

"Engage with experimental weapon Epsilon."

-> END

=== voss_country_home_defeated ===

"Shit! Of course that incompetent machine would design a useless ship!"

-> END

// Voss orders a withdrawal.

=== voss_retreat ===

{shuffle:
- "Tsk! All forces, fighting retreat. They'll pay for this."
- "All divisions, withdraw! Rear guard, cover!"
- "Break off, you useless incompetents! And you, {voss_epithet}... You will answer for this crime."
}
-> END
