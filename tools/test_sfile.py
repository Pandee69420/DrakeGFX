"""Run with python -m unittest discover -s tools."""
import json
import unittest
from urllib.parse import urlsplit
from sfile import ASSETS, LIMIT, RETIRED, UPLOADERS, index, match, parse_listing


class SFileTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.roster = index(json.loads((ASSETS / "roster/heroes.json").read_text(encoding="utf8")))

    def test_direction_and_starting_skins(self):
        for name in ["FIX UPDATE Dyrroth KOF - Default", "Dyrroth KOF - Replace Default",
                     "Default - Dyrroth KOF", "Dyrroth Replace Default to KOF"]:
            self.assertEqual(match(name, self.roster), "dyrroth:851:853")
        self.assertEqual(match("Dyrroth KOF Replace Basic", self.roster), "dyrroth:852:853")
        self.assertEqual(match("Martis AOT - Luckybox", self.roster), "martis:584:587")
        self.assertEqual(match("Martis Luckybox to AOT", self.roster), "martis:584:587")
        self.assertEqual(match("DEFAULT Dyrroth KOF Optimized v2", self.roster), "dyrroth:851:853")
        self.assertEqual(match("UPDATE - Dyrroth KOF Replace Basic - K4IJ1", self.roster), "dyrroth:852:853")
        self.assertEqual(match("3. Special Rock Star - Sun Collector", self.roster,
                               "https://sfile.co/4bW0iugsVaI"), "sun:273:278")
        self.assertEqual(match("Balmond Collector Titans - Default", self.roster), "balmond:021:100211")

    def test_reject_ambiguous_and_unrelated(self):
        for name in ["Natan Starlight - Elite", "Backup Martis", "Martis AOT - Starlight", "Default - Martis Starlight",
                     "Special Rock Star - Sun Collector", "Balmond Collector - Default",
                     "Default Logo - Dyrroth KOF", "Dyrroth KOF - Basic Backup",
                     "Martis AOT - AOT", "Dyrroth KOF - Default Recall", "Miya Legend - Martis Basic"]:
            self.assertIsNone(match(name, self.roster), name)

    def test_listing_validates_owner_page_and_archive_type(self):
        uid, owner = next(iter(UPLOADERS.items()))
        body = f"""<title>{owner}'s Files</title>
            <link rel="canonical" href="https://sfile.co/user/{uid}/files">
            Page <span>1</span> of <span>1</span>
            <!-- File Icon -->/smallicon/zip.svg <a href="https://sfile.co/x1">A &amp; B</a> 15 MB
            <!-- File Icon -->/smallicon/apk.svg <a href="https://sfile.co/x2">APK</a>
            <!-- File Icon -->/smallicon/zip.svg <a href="https://sfile.co/x3">Huge</a> 250 MB"""
        self.assertEqual(parse_listing(body, uid, 1), (1, [("https://sfile.co/x1", "A & B")]))
        for invalid in [body.replace(owner, "Other"), body.replace(uid, "0"),
                        body.replace("of <span>1", "of <span>2")]:
            with self.assertRaises(ValueError):
                parse_listing(invalid, uid, 1)

    def test_browser_links_are_unique_and_reproducible(self):
        seen = set()
        for key, options in json.loads((ASSETS / "sources.json").read_text(encoding="utf8")).items():
            hosts = [urlsplit(o["url"]).hostname.removeprefix("www.") for o in options]
            self.assertFalse(RETIRED.intersection(hosts))
            entries = [o for o, host in zip(options, hosts) if host == "sfile.co"]
            self.assertLessEqual(len(entries), LIMIT)
            self.assertEqual(len(entries), len({o["uploader"] for o in entries}))
            for option in entries:
                self.assertIn(option["uploader"], UPLOADERS.values())
                self.assertEqual(match(option["name"], self.roster, option["url"]), key)
                self.assertRegex(option["url"], r"^https://sfile\.co/[a-zA-Z0-9]+$")
                self.assertNotIn(option["url"], seen)
                self.assertNotIn("sha256", option)
                self.assertFalse(option.get("direct"))
                seen.add(option["url"])
        self.assertGreater(len(seen), 8000)
