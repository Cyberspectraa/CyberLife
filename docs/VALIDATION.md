# Integration validation

The packager source blob `fcf882d643db953e4ff9c3a9fc1735cc1f07d15b` was independently compiled with `javac --release 17` (OpenJDK 21 toolchain) and exercised against four synthetic input JARs. The merged archive contained all four mod IDs and dependency tables, the race mixin configuration/refmap, and valid entry CRCs. A deliberately conflicting entry was rejected. The test uses dummy class payloads and is not a Forge launch test. Reproduce with `python tools/test-packager.py` (Python 3.11+).

The source-tree audit found only two shared checked-in resource paths: META-INF/mods.toml and pack.mcmeta. The packager handles those explicitly and rejects other non-identical collisions, including future generated resources. All four pinned modules use Minecraft 1.20.1 and Forge 47.4.10.

## Outstanding local checks

- Run the Windows build launcher with JDK 17 and actual Gradle inputs.
- Verify client and dedicated server startup with only CyberLife (and CyberServer server-side) in place of the four standalone mods.
- Check Forge identifies all four existing mod IDs and loads CyberRaces mixins without errors.
- Test existing save data, NPCs, races, classes, quests, shops, intro and Rift credits.
- Verify required external mods remain installed. Do not install the standalone gameplay jars alongside the bundle.
- Season profile management is not included in this release.
