# Chief Navigator 0.6.7 validation

The candidate is based on public 0.6.6 commit `de9418888554b5a5d46ca7b4aab1f73f86ae3e13`. Its changes are taken from the development working copy, limited to Sinni's stellar vignettes (November 23 to December 1). All other development work (Hegemony Expeditionary Fleet, Task Force Peregrini, seeded patrols, location-change events and the Voss Reinforcement Test mission) is excluded.

## Runtime scope

The runtime is the 0.6.6 release JAR (`c6c052c49a8d0653c96ac7a4770fbaa0a7fa93be783354a85f22f28bb232f493`) with five entries replaced and four added. Replaced: `SinniVignetteRewards`, `SinniOneMoreHorizonIntel`, `CompleteOneMoreHorizon`, `BudaiSalvageDialogPlugin` and `ChiefNavigatorPeopleCMD`. Added: `GramatoSalesIncome`, `SinniGiantAmbush`, `SinniGiantAmbush$DefeatListener` and `ChiefNavigatorSinniIllustrationCMD`. The other 362 entries are byte-identical to 0.6.6.

Before patching, the 0.6.6 sources of the five replaced classes were compiled for Java 17 against the 0.6.6 JAR and matched it byte for byte, except `SinniVignetteRewards$KiteDefeatListener`, which differs only in line metadata; its original bytes are kept (the new source compiles to identical instructions). All nine changed or added entries are byte-identical to the development build the user played (`out_local_update_20261128/ChiefNavigator.local-update24-20261130.jar`).

`SinniSystemVignetteScript` differs from development only in comments and is unchanged.

## Data

The data changes are the vignette rules in `rules.csv`, `dialogue/sinni_system_vignettes.ink`, seven illustrations and their `settings.json` entries, the image credits in the README and `THIRD_PARTY_NOTICES.md`, and the One More Horizon line in `docs/CONCEPT.md`.

`rules.csv` was rebuilt from the 0.6.6 file: every non-vignette rule keeps its 0.6.6 text and order, and every vignette rule (id `chiefNavigatorSinniVignette…` or trigger `ChiefNavigatorSinniVignette_…`) matches development. That is 136 added, 55 removed and 49 changed vignette rules. Starsector's native CSV loader accepts all 1,011 rules, and the paginator finds no oversized pages. Every vignette option routes to an existing rule, and the Ink file matches the runtime prose.

## Campaign checks

Run `python tools/verify_campaign.py` from a source checkout under the installed game. All 32 checks pass. `SinniKiteRewardRegression` is removed from the list because it tests the retired main-sequence pirate; `SinniIllustrationCreditRegression` and `SinniGiantAmbushRegression` are added. `CampaignLifecycleRegression` now checks that nothing spawns the retired pirate.

## Limitations

The vignette classes are the ones played in development, but this exact combination (0.6.6 plus the vignettes alone) has not been played. The trinary illustration's license has not been confirmed.
