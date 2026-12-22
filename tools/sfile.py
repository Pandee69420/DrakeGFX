"""Refresh Script Skin MLBB browser links. Run from the project root with --fetch, then --write."""
import argparse
import html
import json
import re
import time
from collections import defaultdict
from pathlib import Path
from urllib.request import urlopen

ASSETS = Path("app/src/main/assets")
CACHE = Path("build")
FIRST = "https://sfile.co/user/714766/files"
PREFIX = "SFile · Script Skin MLBB"
ALIASES = {
    "common": "basic normal", "jujutsukaisen": "jjk", "attackontitan": "aot",
    "hunterhunter": "hxh hunterxhunter", "theaspirants": "aspirant aspirants",
    "theexorcists": "exorcist exorcists", "luckybox": "lucybox",
    "lunarfestival": "lunarfest", "annualstarlight": "annual starlightannual",
    "soulvessels": "vessel vessels soulvessel", "soulvessel": "vessel vessels soulvessels",
    "blazingbounties": "blazing", "dragontamer": "dragon",
    "legend": "legends", "narutoshippuden": "naruto", "neobeast2": "neobeast",
    "kungfupanda": "kfp", "mistbenders": "mistbender", "streetfighter": "sf",
    "mysticmeow": "meowskin", "double11": "1111", "kishindensetsu": "kishin",
    "collectortitans": "collector collectortitan", "legendnexussea": "legend",
    "pacquiaolicensed": "pacquiao", "pace": "9thpace", "9thanniversary": "anniversary9th",
    "finalsmvp": "fmvp", "atomic": "atomicpop", "christmas": "christmast",
    "neobeast": "neobeasts", "dawningstars": "dawning dawningstar",
}
NAMES = {
    "satorugojo": "gojosatoru gojo", "itachiuchiha": "itachi", "sasukeuchiha": "sasuke",
    "kakashihatake": "kakashi", "sakuraharuno": "sakura", "minatonamikaze": "minato",
    "christmascarnival": "christmas", "darkwaterterror": "starlightdarkwater",
    "ryuoutfit2": "ryu", "meowkintracker": "meowkin",
    "patrick": "patrickstar", "videogamedominator": "lucyboxgame luckyboxgame",
}
EXTRAS = {"yi-sun-shin": ["yss"], "popol-and-kupa": ["popol", "popolkupa"]}


def norm(text):
    return re.sub("[^a-z0-9]", "", text.lower())


def pages(fetch):
    url = FIRST
    page = 1
    while True:
        path = CACHE / ("sfile.html" if page == 1 else f"sfile{page}.html")
        if fetch:
            CACHE.mkdir(exist_ok=True)
            time.sleep(1)
            with urlopen(url, timeout=30) as response:
                path.write_bytes(response.read())
        body = path.read_text(encoding="utf8")
        current, total = re.search(r'Page <span[^>]*>(\d+)</span> of <span[^>]*>(\d+)</span>', body).groups()
        if int(current) != page or "Script Skin MLBB" not in body:
            raise ValueError(f"Unexpected page {page}")
        blocks = body.split("<!-- File Icon -->")[1:]
        if not blocks or (page < int(total) and len(blocks) != 25):
            raise ValueError(f"Incomplete listing on page {page}")
        for block in blocks:
            if "/smallicon/zip.svg" in block:
                link, name = re.search(r'<a href="(https://sfile\.co/[a-zA-Z0-9]+)"[^>]*>([^<]+)</a>', block).groups()
                yield link, html.unescape(name.strip())
        if page == int(total):
            break
        page += 1
        url = re.search(fr'href="(https://sfile\.co/user/7147661725370744/files\?page={page})"', body)[1]


def index(heroes):
    result = {}
    for hero in heroes:
        names = defaultdict(set)
        for i, skin in enumerate(hero["skins"]):
            label = norm(skin["label"])
            title = norm(skin["name"])
            aliases = [label, title, label + title, *ALIASES.get(label, "").split(),
                       *NAMES.get(title, "").split()]
            if not i:
                aliases.extend(["default", "deafult"])
            if re.fullmatch(r"s\d+", label):
                aliases.extend(["season", "season" + label[1:]])
            if re.fullmatch(r"(msc|mythic|allstar|valentine|goldenmonth)20\d\d", label):
                aliases.append(label[:-4])
            for alias in filter(bool, aliases):
                names[alias].add(skin["id"])
        # A tier like Elite can describe several different skins of the same hero.
        unique = {key: next(iter(ids)) for key, ids in names.items() if len(ids) == 1}
        for name in [norm(hero["name"]), *EXTRAS.get(hero["slug"], [])]:
            result[name] = hero["slug"], unique
    return result


# These four uploads predate Tempus Admiral, Natan's second Elite skin.
# Only the original file IDs can disambiguate their old tier-only names.
NATAN_CHAOS_HUNTER = {"9jwp5ikmOI9", "4bYbzX70UEt", "30aG0gFP7q2", "vU6n7tuP19Z"}


def match(title, roster, url=""):
    text = re.sub(r"\s*\(\d+\)$", "", title.lower())
    if url.removeprefix("https://sfile.co/") in NATAN_CHAOS_HUNTER:
        text = re.sub(r"\belite\b", "chaos hunter", text)
    text = re.sub(r"^(?:\d+\.(?!\d)\s*|-\s*)", "", text)
    text = re.sub(r"\b(no pw|fix update|updated?|revamped?|revamp|new|fix ui|v\d+|optimized|fixed|fix|skin|script)\b", " ", text)
    text = re.sub(r"\s+", " ", text).strip()
    if " to " in text:
        text = text.replace(" replace ", " ")
    # Both "Hero Target - Replace Starting" and "Starting - Hero Target" occur.
    parts = re.split(r"\s*-\s+(?:replace )?|\s+(?:to|replace)\s+", text)
    if len(parts) == 1:
        # Some older listings omit the dash. Require a complete match on both sides.
        return unique_key([split_pair(text[:i], text[i+1:], roster, False, False)
                           for i, char in enumerate(text) if char == " "])
    if len(parts) == 2:
        return split_pair(*parts, roster, " to " in text, "replace" in text)


def unique_key(keys):
    candidates = set(filter(None, keys))
    return next(iter(candidates)) if len(candidates) == 1 else None


def split_pair(left, right, roster, forward, replace):
    candidates = set()
    a, b = norm(left), norm(right)
    for name, (slug, names) in roster.items():
        if forward:
            start, end = a.removeprefix(name), b.removeprefix(name)
            if (start, end) == (a, b):
                continue
        elif a.startswith(name):
            start, end = b, a[len(name):]
        elif b.startswith(name) and not replace:
            start, end = a, b[len(name):]
        else:
            continue
        source, target = names.get(start), names.get(end)
        if source and target and source != target and target != names["default"]:
            candidates.add(f"{slug}:{source}:{target}")
    return unique_key(candidates)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fetch", action="store_true")
    parser.add_argument("--write", action="store_true")
    args = parser.parse_args()
    heroes = json.loads((ASSETS / "roster/heroes.json").read_text(encoding="utf8"))
    roster = index(heroes)
    path = ASSETS / "sources.json"
    sources = {key: [s for s in options if not s["name"].startswith(PREFIX)]
               for key, options in json.loads(path.read_text(encoding="utf8")).items()}
    known = {s["url"] for options in sources.values() for s in options}
    listings = dict(pages(args.fetch))
    selected, skipped = {}, []
    for url, title in listings.items():
        key = match(title, roster, url)
        if key and url not in known:
            selected.setdefault(key, (url, title))
        else:
            skipped.append(title)
    (CACHE / "sfile-unmatched.txt").write_text("\n".join(skipped), encoding="utf8")
    print(len(listings), "ZIPs,", len(selected), "pairings,", len({k.split(':')[0] for k in selected}),
          "heroes,", sum(not sources.get(k) for k in selected), "new pairings")
    if args.write:
        if not selected:
            raise ValueError("No listings matched")
        for key, (url, title) in selected.items():
            sources.setdefault(key, []).append({"name": f"{PREFIX} · {title}"[:100], "url": url})
        path.write_text(json.dumps({k: v for k, v in sources.items() if v}, ensure_ascii=False,
                                   sort_keys=True, indent=2) + "\n", encoding="utf8")


if __name__ == "__main__":
    main()
