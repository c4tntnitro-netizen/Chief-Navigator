"""Package the committed release with runtime assets and verify every ZIP member."""
from collections import defaultdict
from hashlib import sha1, sha256
import csv
import json
from pathlib import Path
import re
import subprocess
import sys
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo


ROOT = Path(__file__).resolve().parents[1]
CORE = next((parent / "starsector-core" for parent in ROOT.parents
             if (parent / "starsector-core/starfarer.api.jar").is_file()
             and (parent / "jre/bin/java.exe").is_file()), None)
if CORE is None:
    raise SystemExit("Cannot locate Starsector beside the source repository")
IMAGE = re.compile(r"graphics/[\w./ -]+\.(?:png|jpe?g|gif|dds)")


def git(*args):
    return subprocess.check_output(
        ["git", "-c", f"safe.directory={ROOT.as_posix()}", *args], cwd=ROOT
    )


def main():
    # Publication checkouts must not inherit a personal author or old history.
    subprocess.run([sys.executable, str(ROOT / ".githooks" / "check_identity.py"),
                    "history", "HEAD"], cwd=ROOT, check=True)
    metadata = json.loads((ROOT / "mod_info.json").read_text(encoding="utf-8-sig"))
    version = metadata["version"]
    if not re.fullmatch(r"\d+\.\d+\.\d+(?:\.\d+|-beta\.[1-9]\d*)?", version):
        raise SystemExit("Expected a release, hotfix, or numbered beta version")
    if metadata["jars"] != ["jars/ChiefNavigator.jar"]:
        raise SystemExit("Build the stable release jar before packaging")
    commit = git("rev-parse", "HEAD").decode().strip()
    committed = {}
    for entry in git("ls-tree", "-r", "-z", "HEAD").split(b"\0"):
        if entry:
            info, name = entry.split(b"\t", 1)
            committed[name.decode()] = info.split()[2].decode()

    def content(name):
        path = ROOT / name
        if not path.resolve().is_relative_to(ROOT) or not path.is_file():
            raise SystemExit(f"Missing or unsafe release input: {name}")
        data = path.read_bytes()
        blob = sha1(b"blob " + str(len(data)).encode() + b"\0" + data).hexdigest()
        # Git text normalization makes LF/CRLF equivalent for committed text.
        normalized = data.replace(b"\r\n", b"\n")
        text_blob = sha1(b"blob " + str(len(normalized)).encode() + b"\0" + normalized).hexdigest()
        if committed.get(name) not in {blob, text_blob}:
            raise SystemExit(f"Commit the release input before packaging: {name}")
        return data

    selected = {"mod_info.json", "README.md", "LICENSE", "THIRD_PARTY_NOTICES.md",
                "jars/ChiefNavigator.jar", "sounds/chief_navigator/AUDIO_SOURCES.md",
                "chief_navigator.version", "changelog.txt"}
    # Version Checker and LunaLib compare this file with the copy on GitHub
    # main, so it must name the version being released.
    version_file = json.loads(content("chief_navigator.version").decode("utf-8-sig"))
    mv = version_file["modVersion"]
    checker_version = f'{mv["major"]}.{mv["minor"]}.{mv["patch"]}'
    if checker_version != metadata["version"]:
        raise SystemExit(f"chief_navigator.version says {checker_version}, "
                         f"mod_info.json says {metadata['version']}")
    # Development combat missions remain available to the source regression suite.
    # Fail closed if a playable, non-test mission is added in the future.
    mission_list = "data/missions/mission_list.csv"
    if mission_list in committed:
        rows = csv.DictReader(content(mission_list).decode("utf-8-sig").splitlines())
        missions = {row["mission"].strip() for row in rows if row.get("mission")}
        folders = {name.split("/")[2] for name in committed
                   if name.startswith("data/missions/") and name.count("/") >= 3}
        if missions != folders or not all(m.endswith("_test") for m in missions):
            raise SystemExit("Review mission registrations before excluding development missions")
        print(f"Excluded {len(missions)} test missions and their registration file")
    selected.update(name for name in committed if name.startswith("data/")
                    and not name.startswith("data/missions/"))
    notes = f"docs/RELEASE_NOTES_{version}.md"
    if notes in committed:
        selected.add(notes)
    images = set()
    for name in committed:
        if not (name in selected and name.startswith("data/") or name.startswith("src/") and name.endswith(".java")):
            continue
        try:
            text = content(name).decode("utf-8-sig")
        except UnicodeDecodeError:
            continue  # Binary data files are still included in the runtime payload.
        # These old-save identifiers are compared as strings, never loaded as textures.
        # Keep validation strict for the same paths in any other code or data.
        if name == "src/chiefnavigator/quest/SinniContact.java":
            for portrait in ("chief_navigator_sinni.png", "chief_navigator_sinni_black.png"):
                text = text.replace(f'saved.equals("graphics/portraits/{portrait}")', "")
        if name == "src/chiefnavigator/quest/PagasaeCloudDecks.java":
            text = text.replace('RETIRED_BACKGROUND = "graphics/backgrounds/chief_navigator_pagasae_cloud_floor_v1.jpg"', "")
        images.update(IMAGE.findall(text))
        # Keep all matching local assets for dynamically composed path prefixes.
        for literal in re.findall(r'"(graphics/[^"\r\n]*)"', text):
            if IMAGE.fullmatch(literal):
                continue
            images.update(asset for asset in committed if asset.startswith(literal))
    for image in images:
        if image in committed:
            selected.add(image)
        elif not (CORE / image).is_file():
            raise SystemExit(f"Missing referenced image in mod and base game: {image}")

    sounds = json.loads(content("data/config/sounds.json").decode("utf-8-sig"))
    for cues in sounds["music"].values():
        for cue in cues:
            name = f'{cue["source"]}/{cue["file"]}'
            if name in committed:
                selected.add(name)
            elif (CORE / name).is_file():
                continue  # Native music stays in the installed game.
            elif (CORE / cue["source"]).is_file():
                with ZipFile(CORE / cue["source"]) as native_music:
                    if cue["file"] not in native_music.namelist():
                        raise SystemExit(f"Missing native music track: {name}")
            else:
                raise SystemExit(f"Missing music in mod and base game: {name}")
    for key, cues in sounds.items():
        if key != "music":
            selected.update(cue["file"] for cue in cues)
    selected.update(metadata["jars"])
    payloads = {name: content(name) for name in sorted(selected)}
    for name, data in payloads.items():
        if name.startswith(("data/missions/", "graphics/source/", "sounds/music/source/")):
            raise SystemExit(f"Development asset in release: {name}")
        if name.startswith("data/") and b"TODO" in data:
            raise SystemExit(f"Unfinished text in release: {name}")
    manifest = {"version": version, "commit": commit,
                "files": {name: sha256(data).hexdigest() for name, data in payloads.items()}}

    output = ROOT / "dist"
    output.mkdir(exist_ok=True)
    if not output.resolve().is_relative_to(ROOT):
        raise SystemExit("Release output must remain inside the project")
    archive = output / f"Chief-Navigator-{version}.zip"
    if archive.exists():
        raise SystemExit(f"Release archive already exists: {archive}")
    payloads["RELEASE_MANIFEST.json"] = (json.dumps(manifest, indent=2) + "\n").encode()
    prefix = "Chief Navigator/"
    with ZipFile(archive, "w", ZIP_DEFLATED, compresslevel=9) as zipped:
        for name, data in payloads.items():
            info = ZipInfo(prefix + name, (2026, 1, 1, 0, 0, 0))
            info.compress_type = ZIP_DEFLATED
            info.external_attr = 0o100644 << 16
            zipped.writestr(info, data, compresslevel=9)
    with ZipFile(archive) as zipped:
        if zipped.testzip() is not None:
            raise SystemExit("Release archive failed CRC verification")
        if set(zipped.namelist()) != {prefix + name for name in payloads}:
            raise SystemExit("Unexpected archive contents")
        for name, data in payloads.items():
            if zipped.read(prefix + name) != data:
                raise SystemExit(f"Archive member verification failed: {name}")
    digest = sha256(archive.read_bytes()).hexdigest()
    checksum = output / f"Chief-Navigator-{version}.zip.sha256"
    if not checksum.resolve().is_relative_to(output.resolve()):
        raise SystemExit("Checksum output must remain inside the release directory")
    checksum.write_text(f"{digest}  {archive.name}\n", encoding="utf-8")
    totals = defaultdict(int)
    for name, data in payloads.items():
        totals[name.split("/", 1)[0]] += len(data)
    print(f"PASS: {len(payloads)} verified files; commit {commit}")
    print(f"ZIP: {archive} ({archive.stat().st_size / 1024 / 1024:.1f} MiB)")
    print(f"SHA256: {digest}")
    print("Uncompressed MiB:", {name: round(size / 1024 / 1024, 1) for name, size in totals.items()})


if __name__ == "__main__":
    main()
