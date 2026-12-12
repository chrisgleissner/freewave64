"""Build a stable ZIP from Android resources, DEX and pinned native libraries."""
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

ABIS = {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"}

with ZipFile("resources.apk") as resources, ZipFile("unsigned.apk", "w") as apk:
    def add(name, data, compression=ZIP_DEFLATED):
        entry = ZipInfo(name)
        entry.create_system = 0
        apk.writestr(entry, data, compression)

    for name in sorted(resources.namelist()):
        add(name, resources.read(name), resources.getinfo(name).compress_type)
    for dex in sorted(Path("dex").glob("*.dex")):
        add(dex.name, dex.read_bytes())
    for aar in sorted(Path("deps").glob("*.aar")):
        with ZipFile(aar) as library:
            for name in sorted(library.namelist()):
                parts = name.split("/")
                if len(parts) == 3 and parts[0] == "jni" and parts[1] in ABIS and name.endswith(".so"):
                    add("lib/" + "/".join(parts[1:]), library.read(name))

    with ZipFile("deps/jna-5.18.1.jar") as jna:
        for name in ("AL2.0", "LICENSE"):
            add("licenses/JNA-" + name, jna.read("META-INF/" + name))
