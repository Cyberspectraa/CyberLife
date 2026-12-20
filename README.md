# CyberLife — unified gameplay distribution

Minecraft Forge 1.20.1 / JDK 17. CyberLife combines CyberNpc, CyberRaces, CyberClasses and CyberQuest in one physical JAR; CyberServer stays separate. No GitHub Actions.

## Class books, farewells and missed quests (alpha.28)

The four class books have distinct covers. Each new eligible chest roll has a 1 in 8 chance to add one book. Lootr handles each player's inventory as usual. Existing loot stays as it is. [Book tiers, chest rules and testing](https://github.com/Cyberspectraa/CyberClasses/blob/7660ab022fd125453c12fa411ad4c1c24ae26b02/README.md#finding-books-in-survival).

When one of the Main Seven sees the Rift, their escort can right-click them for a personal goodbye. Confirm to let them cross for everyone. Walking past, closing the dialogue or asking them to stay does not authorise departure. The NPC must reach the Rift. Town ward and workplace rules still apply. [Farewell steps](https://github.com/Cyberspectraa/CyberNpc/blob/c25eb70db608dc4b42547a8de86ba65126587eb8/docs/RIFT_ESCORTS.md).

After departure, accepted unfinished quests for that character move to **Chronicle → Missed**, including for offline players when they return. Completed quests and undiscovered secrets stay as they were. [Multiplayer examples](https://github.com/Cyberspectraa/CyberQuest/blob/75f7aad8b4a9d40a4869e08f4651cb9eabf2692f/docs/MAIN_SEVEN_SECRET_QUESTS.md).

Build from this version of CyberLife to combine the Forge loot indexes. Update both clients and the server. CyberServer stays separate and unchanged.

## Ward protection and upstairs beds (alpha.27)

CyberNpc 0.45.41 protects NPCs and blocks inside an active ward. Players must step outside to fight monsters beyond the edge. Creative operators can still edit the town. [Combat, mining and exceptions](https://github.com/Cyberspectraa/CyberNpc/blob/8d0f25d7d8f87365348c73633a8824b2314ea6c7/docs/WILD_NPC_SPAWN_AREAS.md).

Residents can claim free beds throughout the ward. They try stair approaches when the direct path to another floor fails. Keep a clear landing and a space beside the bed. [Bed claims and test steps](https://github.com/Cyberspectraa/CyberNpc/blob/8d0f25d7d8f87365348c73633a8824b2314ea6c7/docs/NPC_ROUTINES.md). Existing ward corners and valid assignments continue to work.

## Church respawns, automatic beds and daytime posts (alpha.26)

CyberNpc 0.45.39 brings residents back at the configured intro arrival with the church light after a death. The Main Seven and other Main/Town residents keep their assigned routine. They hold their assigned workplace during the day. Alpha.27 removes the original bed search distance limit. Keep the church arrival clear. No additional registration is needed for existing wards and intro points. [Behaviour, exceptions and test steps](https://github.com/Cyberspectraa/CyberNpc/blob/852419b13e4b669cbe2a4f656c60df103ba83626/docs/NPC_ROUTINES.md).

## Town walking (alpha.25)

CyberNpc 0.45.38 uses the current Spawn Ward for residents and guard patrols. Residents walk to saved daytime spots and beds, taking shorter trips when needed. The courier can leave for deliveries. Wild and zombie NPCs keep their own behaviour. No new setup is needed. Keep the Pope's arrival and wait points, both halves of each bed, and any intended escort route inside the ward. [Routine Tool and in-game checks](https://github.com/Cyberspectraa/CyberNpc/blob/98bc3020bee13621c780f45b925cffb7af564acb/docs/NPC_ROUTINES.md).

On repeat Windows builds the launcher now gives PowerShell an explicit backup path when replacing the output. The previous JAR goes to `.cache/CyberLife.previous.jar`.

## Spawn Ward (alpha.24)

CyberNpc 0.45.37 adds an operator-only Spawn Ward and removes the blue spawn-town particle curtain. In Creative, place two Spawn Wards at opposite corners. Each dimension supports one independent pair. The entire height is covered, including the two corner columns. Right-click for coordinates. Break a corner to suspend the ward and replace it to resize. [Behaviour and checks](https://github.com/Cyberspectraa/CyberNpc/blob/082468185009db7207e175840274075a163aa750/docs/WILD_NPC_SPAWN_AREAS.md).

Use the updated CyberLife.jar on both the server and its clients. The separate CyberServer mod does not need a change for this feature.

## Build on Windows

Clone or pull the `development-no-actions` branch and run `build-local.bat`. Git and Temurin JDK 17 must be on PATH. CyberQuest may also require Python 3 for its texture generator; the launcher can install Pillow in an isolated local virtual environment if needed. The existing Gradle launchers verify official Gradle downloads.

The output is `CyberLife.jar`. Install on both client and server, **instead of** CyberNpc.jar, CyberRaces.jar, CyberClasses.jar and CyberQuest.jar. Keep the old jars outside the mods folder as a rollback. Keep CyberServer on the dedicated server. Retain required third-party mods (Pehkui, Photon and their dependencies). Do not load both the bundle and its standalone components.

## Feature development

The four source repositories remain authoritative. `modules.lock.json` pins each tested candidate's source commit, module version and Gradle version. Update a feature in its own repository, then advance the corresponding lock entry here and bump the CyberLife release. Builds fetch exact commits into isolated Git caches, build each feature with its original ForgeGradle/reobfuscation setup, and reuse previously successful module JARs by commit and SHA-256. Use `build-local.bat -Rebuild` to bypass the artifact cache.

The packager preserves all four Forge mod IDs, asset namespaces, Java package names, networking, and dependency declarations. It combines the four mods.toml bodies and additive Forge global loot modifier indexes, preserves the production MixinConfigs manifest and refmap, and rejects conflicting resources or unsupported nested/signed/modular JARs. Pack metadata is replaced with a shared format-15 resource description. No IDs are renamed. Forge will still show four internal gameplay mod entries in the single CyberLife JAR.

Existing feature source directories and CyberServer are not modified by builds. Failed work directories and module logs remain locally available for diagnosis; successful disposable build trees are cleaned up. Source pins are fixed, but upstream Gradle dependencies and downloaded generated assets may still change.

## Status

Initial integration candidate. The standalone packager passed Java 17-targeted compilation and a synthetic four-JAR merge/collision test; the actual Forge module builds and Minecraft runtime have **not** been tested. See `docs/VALIDATION.md`. Validate both client and dedicated server loading, all four internal mod IDs, character creation, class selection, dialogue/trades, quests and the Rift/intro. Back up a test world and check existing player and NPC data. Do not replace a live server before testing. A future season profile system is outside this integration change.

## Unified configuration and Discord (alpha.18)

CyberLife now generates one `config/cyberlife.toml` per installation. First startup imports the old HUD/dialogue TOMLs, retaining them as backups. The server copy controls NPC spawns, town safety, shops and Rift escort settings; client copies control local HUD, dialogue voice and Rift ambience. All defaults preserve prior behaviour. See [configuration guide](https://github.com/Cyberspectraa/CyberNpc/blob/development-no-actions/docs/CYBERLIFE_CONFIG.md).

The optional Discord post office runs inside the separate CyberServer 0.2.10 dedicated-server mod. Private settings remain `config/cyberserver/discord-mail.properties`; never package bot credentials with CyberLife. Existing postal queues are unchanged. [Discord setup](https://github.com/Cyberspectraa/CyberServer/blob/development-no-actions/docs/DISCORD_POST_OFFICE.md).
