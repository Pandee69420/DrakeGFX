"""Run with python -m unittest discover -s tools."""
import json
import unittest
from sfile import ASSETS, PREFIX, index, match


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

    def test_reject_ambiguous_and_unrelated(self):
        for name in ["Natan Starlight - Elite", "Backup Martis", "Martis AOT - Starlight", "Default - Martis Starlight",
                     "Martis AOT - AOT", "Dyrroth KOF - Default Recall", "Miya Legend - Martis Basic"]:
            self.assertIsNone(match(name, self.roster), name)

    def test_browser_links_are_unique_and_reproducible(self):
        seen = set()
        for key, options in json.loads((ASSETS / "sources.json").read_text(encoding="utf8")).items():
            entries = [o for o in options if o["name"].startswith(PREFIX)]
            self.assertLessEqual(len(entries), 1)
            for option in entries:
                title = option["name"].removeprefix(PREFIX + " · ")
                self.assertEqual(match(title, self.roster, option["url"]), key)
                self.assertRegex(option["url"], r"^https://sfile\.co/[a-zA-Z0-9]+$")
                self.assertNotIn(option["url"], seen)
                self.assertNotIn("sha256", option)
                self.assertFalse(option.get("direct"))
                seen.add(option["url"])
        self.assertTrue(seen)
