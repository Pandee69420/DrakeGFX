"""Build offline catalogue from the MLBBDex repository ZIP documented in DEVELOPMENT.md."""
import json
import re
import sys
import zipfile
from pathlib import Path

out = Path("app/src/main/assets/roster")
out.mkdir(parents=True, exist_ok=True)
archive = zipfile.ZipFile(sys.argv[1])
base = archive.namelist()[0]
assert base == "mlbb-f87524ba1b0af913142fd9f88c5251838326c019/"
heroes = json.loads(archive.read(base + "src/data/game/heroes.json"))
skins = json.loads(archive.read(base + "src/data/game/skins.json"))
catalogue = []
images = 0
for h in heroes:
    slug = h["slug"]
    folder = base + "public/visuels/heros/" + slug + "/"
    art = {Path(p).stem.split("-", 1)[0]: p for p in archive.namelist()
           if p.startswith(folder + "skins/") and p.endswith(".webp")}
    hero = {k: h[k] for k in ("slug", "name", "title", "roles", "lanes", "specialties",
                              "region", "damageType", "attackType")}
    hero["skins"] = []
    for skin in sorted(skins[slug], key=lambda s: s["id"] != h["id"]):
        key = skin["id"]
        image = art.get(key)
        if not image:
            title = re.sub("[^a-z0-9]+", "-", skin["name"].lower()).strip("-")
            image = folder + "illustrations/" + title + ".webp"
            assert image in archive.NameToInfo
        file = f"{slug}-{key}.webp"
        if image:
            (out / file).write_bytes(archive.read(image))
            images += 1
            if key == h["id"]:
                banner = folder + "illustrations/" + Path(image).name.split("-", 1)[1]
                if banner in archive.NameToInfo:
                    hero["banner"] = slug + ".webp"
                    (out / hero["banner"]).write_bytes(archive.read(banner))
        else:
            print("missing", slug, key)
        hero["skins"].append(dict(id=key, name=skin["name"], label=skin["label"] or
                                  skin["rarity"] or "", image=file if image else ""))
    assert hero["skins"][0]["id"] == h["id"]
    catalogue.append(hero)
(out / "heroes.json").write_text(json.dumps(catalogue, ensure_ascii=False), encoding="utf8")
print(len(heroes), images, sum("banner" in h for h in catalogue))
