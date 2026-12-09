# Chief Navigator 0.6.7.1 (hotfix) validation

The candidate is based on public `main` commit `ed6e09a26f0dbe7db07e741a07dc7b0bd14536e9` (0.6.7 plus Version Checker and LunaLib update checking). Its only runtime change is the Starsector 0.98.5a-RC10 Threat construction fix. It is published as a GitHub pre-release from the `release/0.6.7.1-hotfix` branch; `main` and its `chief_navigator.version` stay at 0.6.7, so update checkers keep pointing at 0.6.7 until save compatibility is confirmed.

## Cause

Starsector 0.98.5a-RC10 (December 8, 2026) changed the vanilla `ThreatShipConstructionScript` constructor from `(String variantId, ShipAPI source, float delay, float fadeInTime)` to `(String variantId, float shipCR, ShipAPI source, float delay, float fadeInTime)`, alongside its fix for construction swarms removing ships from reserves. Three classes compiled against the old constructor fail on RC10 with `NoSuchMethodError` when they run: `GautamaReincarnation$GautamaConstruction` (the reported crash when Gautama dies in the final Labor), `GautamaFinalRematchBattleCreationPlugin$MirrorConstructionSmoke` (Ungaikyo's reflections) and `ThreatxusFabricationSystem` (Tetsu Kannon). Each now passes `-1` as the new `shipCR` argument, the value vanilla's own `ThreatSwarmAI` passes, so constructed ships keep their normal CR.

## Runtime scope

The runtime is the 0.6.7 release JAR with those three entries replaced; the other 368 entries are byte-identical. Before patching, the 0.6.7 sources of the three files were compiled for Java 17 against the 0.6.7 JAR and matched it byte for byte, except `ThreatxusFabricationSystem$Ledger`, which differs only in line metadata; its original bytes are kept. The three replaced entries are byte-identical to the development build `out_local_update_20261128/ChiefNavigator.local-update37-20261209.jar`.

## Version number

`chief_navigator.version` carries `"patch": "7.1"`. LunaLib's version checker reads `patch` as a string and compares its leading number, then the remainder, so `7.1` sorts after `7` and before `8`. The packager accepts a fourth version number for hotfixes.

## Checks

- On the RC10 API with the game's bundled Java 17, the 0.6.7 JAR reproduces the reported `NoSuchMethodError` at `GautamaReincarnation.java:556` and in `MirrorConstructionSmoke`. The hotfix JAR links: Gautama's construction reaches vanilla construction code, and the reflection smoke constructs.
- A constant-pool check of every reference the JAR makes into `starfarer.api.jar`, comparing the RC7 and RC10 APIs, finds no removed or changed member (the 0.6.7 JAR showed exactly the three constructor calls above).
- No data, rules or asset changes.

## Limitations

Not played in game on RC10. Loading 0.6.7 saves has not been confirmed. This JAR does not link on Starsector RC9 or earlier.
