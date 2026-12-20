"""Synthetic packager smoke test; Python 3.11+, JDK 17+. No Forge or network."""
from pathlib import Path
from tempfile import TemporaryDirectory
import json
import subprocess
import tomllib
import zipfile

SOURCE = Path(__file__).with_name("MergeMods.java").resolve()
MODS = ["cybernpc", "cyberraces", "cyberclasses", "cyberquest"]
INDEX = "data/forge/loot_modifiers/global_loot_modifiers.json"
LOOT = {"cyberraces": "dwarf_fortune", "cyberclasses": "class_books"}

with TemporaryDirectory() as tmp:
    root = Path(tmp)
    subprocess.run(["javac", "--release", "17", "-d", tmp, str(SOURCE)], check=True)
    args = ["java", "-cp", tmp, "MergeMods", str(root / "combined.jar"), "0.1.0-alpha.1"]
    for mod in MODS:
        jar = root / (mod + ".jar")
        with zipfile.ZipFile(jar, "w") as z:
            z.writestr("META-INF/mods.toml",
                       'modLoader="javafml"\nloaderVersion="[47,)"\nlicense="All Rights Reserved"\n\n'
                       f'[[mods]]\nmodId="{mod}"\nversion="1.0"\n'
                       f'[[dependencies.{mod}]]\nmodId="forge"\nmandatory=true\n')
            z.writestr("pack.mcmeta", '{"pack":{"pack_format":15}}')
            if mod in LOOT:
                name = LOOT[mod]
                ids = [f"{mod}:{name}"]
                if mod == "cyberclasses":
                    ids.append("cyberraces:dwarf_fortune")  # overlapping entry
                z.writestr(INDEX, json.dumps(dict(replace=False, entries=ids),
                                             sort_keys=mod == "cyberraces", indent=2))
                z.writestr(f"data/{mod}/loot_modifiers/{name}.json", "{}")
            manifest = "Manifest-Version: 1.0\r\n"
            if mod == "cyberraces":
                manifest += "MixinConfigs: cyberraces.mixins.json\r\n"
                z.writestr("cyberraces.mixins.json", "{}")
                z.writestr("cyberraces.refmap.json", "{}")
            z.writestr("META-INF/MANIFEST.MF", manifest + "\r\n")
            z.writestr("com/cyberspectraa/" + mod + "/Example.class", b"dummy-test-class")
        args += [mod, "1.0", str(jar)]
    subprocess.run(args, check=True)
    with zipfile.ZipFile(root / "combined.jar") as z:
        metadata = tomllib.loads(z.read("META-INF/mods.toml").decode())
        assert [m["modId"] for m in metadata["mods"]] == MODS
        assert set(metadata["dependencies"]) == set(MODS)
        assert b"MixinConfigs: cyberraces.mixins.json" in z.read("META-INF/MANIFEST.MF")
        assert "cyberraces.refmap.json" in z.namelist()
        assert z.namelist().count(INDEX) == 1
        assert json.loads(z.read(INDEX)) == dict(
            replace=False, entries=["cyberraces:dwarf_fortune", "cyberclasses:class_books"])
        for mod, name in LOOT.items():
            assert f"data/{mod}/loot_modifiers/{name}.json" in z.namelist()
        assert z.testzip() is None
    quest = root / "cyberquest.jar"
    original = quest.read_bytes()
    for invalid, error in [
        (dict(replace=True, entries=[]), "Expected additive"),
        (dict(replace=False, entries=["cyberquest:missing"]), "Missing Forge loot modifier"),
        (dict(replace=False, entries=[42]), "Invalid Forge loot modifier ID"),
    ]:
        with zipfile.ZipFile(quest, "a") as z:
            z.writestr(INDEX, json.dumps(invalid))
        failed = subprocess.run(args, capture_output=True, text=True)
        assert failed.returncode != 0 and error in failed.stderr
        quest.write_bytes(original)
    for mod in MODS[:2]:
        with zipfile.ZipFile(root / (mod + ".jar"), "a") as z:
            z.writestr("conflict.txt", mod)
    failed = subprocess.run(args, capture_output=True, text=True)
    assert failed.returncode != 0 and "collision" in failed.stderr
    print("Synthetic merge, metadata, mixins, shared loot index and collision rejection passed.")
