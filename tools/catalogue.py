"""Build the offline catalogue from the current and previous MLBBDex ZIPs in DEVELOPMENT.md."""
import json
import re
import sys
import zipfile
from pathlib import Path

out = Path("app/src/main/assets/roster")
out.mkdir(parents=True, exist_ok=True)
archive = zipfile.ZipFile(sys.argv[1])
base = archive.namelist()[0]
assert base == "mlbb-e25f3968dc407fbd98559d10a2e3c698a984ba6d/"
heroes = json.loads(archive.read(base + "src/data/game/heroes.json"))
skins = json.loads(archive.read(base + "src/data/game/skins.json"))
# The December 21 sync dropped 19 IDs, including skins used by existing pairings.
# Keep their original metadata and art without replacing any current records.
previous = zipfile.ZipFile(sys.argv[2])
old_base = "mlbb-f87524ba1b0af913142fd9f88c5251838326c019/"
old_skins = json.loads(previous.read(old_base + "src/data/game/skins.json"))
assert old_skins.keys() <= skins.keys()
catalogue = []
images = 0
for h in heroes:
    slug = h["slug"]
    folder = "public/visuels/heros/" + slug + "/"
    art = {Path(p).stem.split("-", 1)[0]: (source, root, p)
           for source, root in [(previous, old_base), (archive, base)]
           for p in source.namelist()
           if p.startswith(root + folder + "skins/") and p.endswith(".webp")}
    hero = {k: h[k] for k in ("slug", "name", "title", "roles", "lanes", "specialties",
                              "region", "damageType", "attackType")}
    hero["skins"] = []
    entries = {s["id"]: s for s in old_skins.get(slug, [])}
    entries.update({s["id"]: s for s in skins[slug]})
    for skin in sorted(entries.values(), key=lambda s: s["id"] != h["id"]):
        key = skin["id"]
        if key in art:
            source, root, image = art[key]
        else:
            title = re.sub("[^a-z0-9]+", "-", skin["name"].lower()).strip("-")
            path = folder + "illustrations/" + title + ".webp"
            source, root = (archive, base) if base + path in archive.NameToInfo else (previous, old_base)
            image = root + path
        file = f"{slug}-{key}.webp"
        (out / file).write_bytes(source.read(image))
        images += 1
        if key == h["id"] and key in art:
            banner = root + folder + "illustrations/" + Path(image).name.split("-", 1)[1]
            if banner in source.NameToInfo:
                hero["banner"] = slug + ".webp"
                (out / hero["banner"]).write_bytes(source.read(banner))
        hero["skins"].append(dict(id=key, name=skin["name"], label=skin["label"] or
                                  skin["rarity"] or "", image=file))
    assert hero["skins"][0]["id"] == h["id"]
    catalogue.append(hero)

# Keep reviewed releases separate from upstream snapshots. These are persistent
# DrakeGFX pairing keys, so retain them when MLBBDex catches up with a release.
by_slug = {hero["slug"]: hero for hero in catalogue}
for release in json.loads(Path(__file__).with_name("skin_releases.json").read_text(encoding="utf8")):
    slug, key = release["hero"], release["id"]
    looks = by_slug[slug]["skins"]
    name = release["name"]
    if not re.fullmatch(r"event-[a-z0-9-]+", key) or any(s["id"] == key for s in looks):
        raise ValueError(f"Invalid or duplicate release key: {slug}/{key}")
    if any(s["name"].casefold() == name.casefold() for s in looks):
        raise ValueError(f"Reconcile the new upstream ID with saved pairings for {slug}/{name}")
    image = f"{slug}-{key}{Path(release['artwork']).suffix}"
    if not (out / image).is_file():
        raise FileNotFoundError(image)
    looks.append(dict(id=key, name=name, label=release["label"], image=image))
    images += 1

(out / "heroes.json").write_text(json.dumps(catalogue, ensure_ascii=False), encoding="utf8")
print(len(heroes), images, sum("banner" in h for h in catalogue))
