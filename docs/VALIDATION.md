# Integration validation

## Alpha.28

Run `python tools/test-packager.py` with Python 3.11+ and JDK 17. The test creates four synthetic input JARs and verifies the mod list, dependency tables, mixin configuration, refmap and checksums. It checks that both Forge loot entries survive once and rejects conflicting resources, missing modifier definitions, invalid IDs and replacing loot indexes. This is a packaging test with dummy classes.

For a gameplay check, open fresh Lootr chests with two different players and check that a second opening of the same inventory does not refill it. See the CyberClasses guide linked from the README to temporarily force a book on a test server. Check all four covers and the two enchanted glints. Try a Rare book before and after class registration.

With two players, ask an off-duty friend to follow. Keep the path and Rift inside the ward. Verify the second player cannot confirm. Try closing the farewell, asking the NPC to stay and removing the Rift before acceptance. Only a confirmed physical crossing should record a normal departure. Check online and returning players' journals, tracking, previous completions and unstarted quests.

## Outstanding local checks

- Run the Windows build launcher with JDK 17 and actual Gradle inputs.
- Verify client and dedicated server startup with only CyberLife (and CyberServer server-side) in place of the four standalone mods.
- Check Forge identifies all four existing mod IDs and loads CyberRaces mixins without errors.
- Test existing save data, NPCs, races, classes, quests, shops, intro and Rift credits.
- Verify required external mods remain installed. Do not install the standalone gameplay jars alongside the bundle.
- Season profile management is not included in this release.
