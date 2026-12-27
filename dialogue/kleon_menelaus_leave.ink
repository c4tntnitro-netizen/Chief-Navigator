VAR spartan_successor = false
// After HorusWing departs, in Kleon's menu at FOB Ithaca.
* ["Where's Menelaus?"] -> kleon_menelaus_leave


=== kleon_menelaus_leave ===

{not spartan_successor:The Spartan commodore betrays nothing.}

"On leave."

* ["Then... who's commanding the station?"] -> kleon_menelaus_leave_2


=== kleon_menelaus_leave_2 ===

{spartan_successor:
"I am. Until the Strategos returns."
- else:
"I am."

Aias Kleon permits himself a rare smirk.

"Until the Strategos returns."
}

* [Continue.] -> kleon_menu

// Kleon's station services after HorusWing leaves. Pending tasks use their existing checks.
// * [Access station services.]
// * [Review the Labor assignments.]
// * [Review the recorded briefing on Country Home.]
