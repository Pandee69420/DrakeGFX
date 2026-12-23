"""Refresh credited SFile browser links from public uploader listings, never ZIPs."""
import argparse
import html
import json
import re
import time
from collections import defaultdict
from pathlib import Path
from urllib.parse import urlsplit
from urllib.request import urlopen

ASSETS = Path("app/src/main/assets")
CACHE = Path("build/sfile-listings")
LIMIT = 3
# Existing collections first, then other creators by public download count.
UPLOADERS = {
    "7147661725370744": "Script Skin MLBB",
    "7955471775754238": "mawan",
    "6959101708516498": "Ronzmlbb",
    "7344261738111681": "Akira Official",
    "6820211697273814": "vemozky",
    "6797971695661675": "Dany Oktavian",
    "6940411706280184": "Cosmos Quantum",
    "8086211784268298": "Kyellmlbb",
    "8265081796416157": "YT Fanxz",
    "7379621740648618": "K4IJ1",
    "7306791735554302": "Crow1",
    "7210841729448039": "Bhakemon",
}
GAP_ONLY = {"Crow1", "Bhakemon"}
RETIRED = {"safefileku.com", "scriptmlbb.com"}
ALIASES = {
    "common": "basic normal", "jujutsukaisen": "jjk", "attackontitan": "aot",
    "hunterhunter": "hxh hunterxhunter", "theaspirants": "aspirant aspirants",
    "theexorcists": "exorcist exorcists", "luckybox": "lucybox",
    "lunarfestival": "lunarfest", "annualstarlight": "annual starlightannual annualstar",
    "starlight": "sl startlight", "champion": "champions", "stun": "stunskin",
    "soulvessels": "vessel vessels soulvessel", "soulvessel": "vessel vessels soulvessels",
    "blazingbounties": "blazing", "dragontamer": "dragon",
    "legend": "legends", "narutoshippuden": "naruto", "neobeast2": "neobeast",
    "kungfupanda": "kfp kungfu", "mistbenders": "mistbender", "streetfighter": "sf",
    "mysticmeow": "meowskin", "double11": "1111", "kishindensetsu": "kishin",
    "collectortitans": "collector collectortitan",
    "pacquiaolicensed": "pacquiao", "pace": "9thpace", "9thanniversary": "anniversary9th",
    "finalsmvp": "fmvp", "atomic": "atomicpop", "christmas": "christmast",
    "neobeast": "neobeasts", "dawningstars": "dawning dawningstar hero",
    "nexussea": "1111", "clouds": "beyondtheclouds btc", "seasons": "season eternalseasons",
    "avatarannounced": "avatar avatarkatara", "spongebobsquarepants": "spongebob",
    "transformers": "transformer", "covenant": "shadowcovenant",
    "as2024": "allstar", "as2025": "allstar", "as": "allstar",
    "special10th": "10th anniversary10th", "collector10th": "10th anniversary10th",
    "epic10th": "10th anniversary10th", "legendnexussea": "legend legendnexus nexussea",
}
NAMES = {
    "satorugojo": "gojosatoru gojo", "itachiuchiha": "itachi", "sasukeuchiha": "sasuke",
    "kakashihatake": "kakashi", "sakuraharuno": "sakura", "minatonamikaze": "minato",
    "christmascarnival": "christmas", "darkwaterterror": "starlightdarkwater",
    "ryuoutfit2": "ryu streetfighter2 streetfighteroutfit2", "meowkintracker": "meowkin",
    "librashiryu": "libra saintseiyalibra", "dragonshiryu": "saintseiyadragon",
    "sagittariusseiya": "saintseiyasagittarius sagitariusseiya sagittariussaiya",
    "pegasusseiya": "saintseiyapegasus pegasussaiya",
    "phoenixikki": "saintseiyaphoenix", "leoikki": "saintseiyaleo",
    "aang": "avataraang", "seabreezewhimsy": "basic", "beyondthecloudsxavier": "cloud",
    "starforgersglory": "specialstarforger", "rockstar": "specialrockstar",
    "wickedflames": "collectorwickedflames",
    "stellarbriliance": "stellarbrilliance m4prime", "mrkrabs": "mrcrab mrcrabs",
    "mikasa": "aotmikasa", "cosmicfinality": "m7prime", "sakurawishes": "specialsakura",
    "amethystdance": "specialamethyst",
    "yujiitadori": "itadori itadoriyuji", "thenavigator": "nexussea",
    "celestialrebel": "collectortitans collectortitan", "vulcanlionheart": "collectortitans collectortitan",
    "cosmicblaze": "m6prime", "fiendhunter": "m3prime", "cosmicdragon": "m5prime",
    "patrick": "patrickstar", "videogamedominator": "lucyboxgame luckyboxgame",
}
EXTRAS = {"yi-sun-shin": ["yss"], "popol-and-kupa": ["popol", "popolkupa"],
          "guinevere": ["guin"], "hayabusa": ["haya"], "lancelot": ["lance"], "luo-yi": ["louyi"]}


def norm(text):
    return re.sub("[^a-z0-9]", "", text.lower())


def parse_listing(body, uid, page):
    """Reject incomplete pages and mismatched uploaders before assigning credit."""
    title = re.search(r"<title>(.*?)</title>", body)
    owner = html.unescape(title[1]).removesuffix("'s Files").strip() if title else ""
    pagination = re.search(r'Page <span[^>]*>(\d+)</span> of <span[^>]*>(\d+)</span>', body)
    path = f"https://sfile.co/user/{uid}/files"
    url = path if page == 1 else f"{path}?page={page}"
    if (owner != UPLOADERS[uid] or f'rel="canonical" href="{url}"' not in body
            or not pagination or int(pagination[1]) != page):
        raise ValueError(f"Unexpected listing at {url}")
    total = int(pagination[2])
    blocks = body.split("<!-- File Icon -->")[1:]
    if not blocks or page > total or (page < total and len(blocks) != 25):
        raise ValueError(f"Incomplete listing at {url}")
    entries = []
    for block in blocks:
        if "/smallicon/zip.svg" not in block:
            continue
        link = re.search(r'<a href="(https://sfile\.co/[a-zA-Z0-9]+)"[^>]*>([^<]+)</a>', block)
        if not link:
            raise ValueError(f"Missing file link at {url}")
        size = re.search(r'([\d.]+)\s+(MB|GB)\b', block)
        if size and (size[2] == "GB" or float(size[1]) > 192):
            continue
        entries.append((link[1], html.unescape(link[2].strip())))
    return total, entries


def pages(uid, fetch):
    folder = CACHE / uid
    folder.mkdir(parents=True, exist_ok=True)
    page = 1
    while True:
        path = folder / f"{page}.html"
        if fetch:
            url = f"https://sfile.co/user/{uid}/files"
            if page > 1:
                url += f"?page={page}"
            time.sleep(1)
            with urlopen(url, timeout=30) as response:
                data = response.read()
            total, entries = parse_listing(data.decode("utf8"), uid, page)
            path.write_bytes(data)
        else:
            total, entries = parse_listing(path.read_text(encoding="utf8"), uid, page)
        yield from entries
        if page == total:
            break
        page += 1


def index(heroes):
    result = {}
    for hero in heroes:
        names = defaultdict(set)
        for i, skin in enumerate(hero["skins"]):
            label = norm(skin["label"])
            title = norm(skin["name"])
            aliases = [label, title, label + title, *ALIASES.get(label, "").split(),
                       *NAMES.get(title, "").split()]
            # Some uploaders abbreviate e.g. "Elite Vanguard Elite" to "Elite Vanguard".
            first = norm(skin["name"].split()[0])
            if label in {"elite", "special", "epic", "starlight"} and len(first) >= 4:
                aliases.append(label + first)
            if not i:
                aliases.extend(["default", "deafult"])
            if re.fullmatch(r"s\d+", label):
                aliases.extend(["season", "seasons", "season" + label[1:]])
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
# These Sun Collector listings predate Celestial Rebel.
SUN_WICKED_FLAMES = {"4bW0iugsVaI", "44FXJi0c8w8", "6W0WWvrtTy8", "A4RWuqCXyv7"}


def match(title, roster, url=""):
    text = re.sub(r"\s*\(\d+\)$", "", title.lower())
    # Keep the original credit in the UI. Only normalize recognized filename suffixes for matching.
    text = re.sub(r"\s+(?:-\s*)?(?:k4ij1|kaijich|dany oktavian|yt fanxz|(?:by )?(?:kazeo|vemozky)(?: ?official)?|by moodyscript)$", "", text)
    text = re.sub(r"\s+(?:- ?)?\d{1,2} (?:jan|feb|frb|mar|apr|mei|jun|jul|agu|sep|okt|nov|des) 2[3456](?=$| replace )", "", text)
    text = re.sub(r"\s+f[1-4]$", "", text)
    if re.search(r"\b(backup|recall|logo|emote|spawn|interface|painted|vignette|border)\b", text):
        return None
    file_id = url.removeprefix("https://sfile.co/")
    if file_id in NATAN_CHAOS_HUNTER:
        text = re.sub(r"\belite\b", "chaos hunter", text)
    if file_id in SUN_WICKED_FLAMES:
        text = text.replace("sun collector", "sun wicked flames")
    text = re.sub(r"^(?:\d+\.(?!\d)\s*|\d+(?=[a-z])(?!th|st |nd |rd )|-\s*)", "", text)
    text = re.sub(r"\b(no pw|fix update|update bug|updates?|updated|revamped?|revamp|new|fix ui|fix size|v\d+|optimized|fixed|fix|skin|script)\b", " ", text)
    text = re.sub(r"\blapu\s*-\s*lapu\b", "lapulapu", text)
    text = re.sub(r"\s+x\s+(?!borg\b)", " ", text).replace(" 39 s ", "s ")
    text = re.sub(r"\s+", " ", text).strip(" -")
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


def refresh(original, roster, fetch=False):
    result = {}
    for key, options in original.items():
        kept = [o for o in options if urlsplit(o["url"]).hostname.removeprefix("www.")
                not in RETIRED | {"sfile.co"}]
        if kept:
            result[key] = kept

    seen = set()
    counts = defaultdict(int)
    unmatched = []
    for uid, owner in UPLOADERS.items():
        selected = set()
        added = covered = 0
        for url, title in pages(uid, fetch):
            if url in seen:
                continue
            seen.add(url)
            key = match(title, roster, url)
            if not key or len(title) > 100:
                unmatched.append(f"{owner}\t{title}")
                continue
            # Listings are newest first. Limit each uploader to one ZIP per pairing.
            if key in selected or (owner in GAP_ONLY and key in result) or counts[key] >= LIMIT:
                continue
            selected.add(key)
            if key not in result:
                covered += 1
            result.setdefault(key, []).append({"name": title, "url": url, "uploader": owner})
            counts[key] += 1
            added += 1
        print(owner, added, "links,", covered, "previously uncovered in this run")
        if not added and owner not in GAP_ONLY:
            raise ValueError(f"No matches for {owner}")
    (CACHE / "unmatched.txt").write_text("\n".join(unmatched), encoding="utf8")
    print(len(seen), "ZIPs,", sum(counts.values()), "SFile links across", len(counts), "pairings")
    print(len(result), "total pairings,", len(result.keys() - original.keys()), "added,",
          len(original.keys() - result.keys()), "lost")
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fetch", action="store_true")
    parser.add_argument("--write", action="store_true")
    args = parser.parse_args()
    heroes = json.loads((ASSETS / "roster/heroes.json").read_text(encoding="utf8"))
    path = ASSETS / "sources.json"
    result = refresh(json.loads(path.read_text(encoding="utf8")), index(heroes), args.fetch)
    if args.write:
        path.write_text(json.dumps(result, ensure_ascii=False, sort_keys=True, indent=2) + "\n", encoding="utf8")


if __name__ == "__main__":
    main()
