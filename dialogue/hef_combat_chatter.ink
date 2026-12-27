// Combat lines in rules.csv under ChiefNavigatorHefChatter.
// Sinni hears these after she breaks the encryption. HefIntercepts supplies the names.
VAR squadron_name = "Terra"
VAR random_squadron = "Aquila"
VAR commander = "Avi"
VAR force = "Peregrinus"

-> END

// ========================================
// LONG RANGE STRIKE SQUADRONS (LRSS)
// ========================================

// Squadron name randomly assigned externally.
// Retain the same callsign for arrival and departure.

=== lrss_arrival ===

{shuffle:
- "{squadron_name} Squadron reporting to the AO. Executing strike patterns."
- "{squadron_name} Squadron on station. Beginning attack run."
- "{squadron_name} Squadron entering the AO. Weapons free."
- "{squadron_name} Squadron. Strike package inbound."
}

-> END

=== lrss_attack ===

{shuffle:
- "Executing combat patterns."
- "Target acquired. Beginning attack run."
- "Ordnance away."
}

-> END

=== lrss_departure ===

{shuffle:
- "{squadron_name} Squadron. Strike mission complete. RTB."
- "{squadron_name} Squadron. Ordnance expended. Returning to base."
- "Strike complete. Good hunting, fleet. {squadron_name} out."
}

-> END


// ========================================
// GENERIC HEF COMBAT CHATTER
// ========================================

=== hef_combat ===

{shuffle:
- "Executing combat patterns."
- "We survived the Abyss! You're nothing!"
- "Remember the crossing, boys!"
- "For the Fourteenth!"
- "Hold formation!"
- "Drive them off!"
- "Clear comms, damn it! Commodore says the enemy nav's broken our encryption."
}

-> END


// LRSS incoming

=== hef_lrss_incoming ===

{shuffle:
- "Your move, flyboys!"
- "Get 'em, LRSS!"
- "That's our fighter cover!"
- "Give 'em hell, boys!"
- "Strike package inbound! Keep them occupied!"
}

-> END


// Incoming transverse ambush or Voss fleet

=== hef_reinforcements_incoming ===

{shuffle:
- "Reinforcements!"
- "Backup! Thank Ludd!"
- "{commander} came through!"
- "Ha! Where's your nav now?"
- "We've got them between us!"
- "It's {force}! About damn time!"
}

-> END


// Q-ships revealing themselves

=== hef_qship_reveal ===

{shuffle:
- "Surprise, idiot."
- "Cowards! Here comes a real fight!"
- "Civilian transponder disengaged. Weapons free!"
- "You picked the wrong convoy!"
}

-> END


// Trigger when a reinforcement fight fails.

=== hef_reinforcement_failure ===

{shuffle:
- "Huh? Why aren't we getting reinforcement updates?"
- "Where the hell are our reinforcements?"
- "They knew we were coming!"
- "How were they reading our jump solutions?"
- "{random_squadron}, requesting retreat coordinates!"
}

-> END

// HEF losing the engagement

=== hef_desperation ===

{shuffle:
- "We didn't survive the Abyss for this!"
- "Hold together! Remember the crossing!"
- "We're too far from home to die here."
- "Damn it, Commodore! Where's the relief fleet?!"
- "We survived worse than this!"
}

-> END


// HEF ship destroyed

=== hef_destroyed ===

{shuffle:
- "No! We didn't come this far to--"
- "May Ludd preserve us."
- "Abandon ship! All hands, abandon--"
- "We're not going home."
- "After everything we--"
}

-> END
