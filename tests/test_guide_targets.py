import json
from pathlib import Path
import unittest


class GuideTargetTest(unittest.TestCase):
    def test_territories_and_aliases(self):
        rows = json.loads(Path("assets/guide_targets.json").read_text(encoding="utf8"))
        names = {}
        for title, regions, *aliases in rows:
            self.assertNotIn(title, names)
            names[title] = regions.split()
            self.assertTrue(names[title])
            for code in names[title]:
                self.assertRegex(code, r"^[a-z]{2}$")
            for label in [title, *aliases]:
                self.assertTrue(label.strip())
                self.assertNotIn("://", label)
        self.assertGreaterEqual(len(names), 51)
        self.assertTrue({"dk", "se", "nl", "no", "fi"} <= set(names["Viaplay"]))
        self.assertIn("gb", names["Sky Sports Main Event"])
        self.assertIn("tt", names["Disney+ Premium Caribbean"])
        self.assertIn("cy", names["Cytavision PPV3"])
        self.assertIn("pt", names["DAZN Eleven 1 Portugal"])
