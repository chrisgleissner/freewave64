"""Check that a published APK contains the advertised install and offline voice inputs."""
from hashlib import sha256
from pathlib import Path
from subprocess import check_output
from zipfile import ZipFile

apk = "FreeWave64.apk"
app_id = Path("app-id.txt").read_text().strip()
badging = check_output(["aapt", "dump", "badging", apk], text=True)
manifest = check_output(["aapt", "dump", "xmltree", apk, "AndroidManifest.xml"], text=True)
assert f"package: name='{app_id}' " in badging
assert f"launchable-activity: name='{app_id}.Main'" in badging
assert f'{app_id}.updates' in manifest

with ZipFile(apk) as archive:
    assert archive.read("assets/sites.txt") == Path("../app/src/main/assets/sites.txt").read_bytes()
    with archive.open("assets/vosk-model-small-en-us-0.15.zip") as model:
        digest = sha256()
        for chunk in iter(lambda: model.read(65536), b""):
            digest.update(chunk)
    assert digest.hexdigest() == "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"
    for abi in ("arm64-v8a", "armeabi-v7a", "x86", "x86_64"):
        for lib in ("libvosk.so", "libjnidispatch.so"):
            assert archive.getinfo(f"lib/{abi}/{lib}").file_size > 0
    assert archive.getinfo("assets/licenses/FreeWave64.txt").file_size > 0

print("APK package, launcher, updater, shortcuts, native libraries and offline voice model verified.")
