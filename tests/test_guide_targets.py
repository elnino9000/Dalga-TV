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
                self.assertRegex(code, r"^(?:[a-z]{2}|int)$")
            for label in [title, *aliases]:
                self.assertTrue(label.strip())
                self.assertNotIn("://", label)
        self.assertGreaterEqual(len(names), 51)
        self.assertTrue({"dk", "se", "nl", "no", "fi"} <= set(names["Viaplay"]))
        self.assertIn("gb", names["Sky Sports Main Event"])
        self.assertIn("tt", names["Disney+ Premium Caribbean"])
        self.assertIn("cy", names["Cytavision PPV3"])
        self.assertIn("pt", names["DAZN Eleven 1 Portugal"])

    def test_football_editions(self):
        rows = json.loads(Path("assets/guide_targets.json").read_text(encoding="utf8"))
        editions = {row[0]: set(row[1].split()) for row in rows}
        for name, region in (("DAZN LaLiga","es"), ("Zona DAZN","it"),
                             ("DAZN Pro League 1","be"), ("Sky Sport Calcio","it"),
                             ("Sky Sport Bundesliga 1","de"), ("Sky Sports Football","gb"),
                             ("TNT Sports 1","gb"), ("UEFA.tv","int")):
            self.assertIn(region, editions[name])
        for name in ("DAZN F1","Sky Sport Basket","Sky Sports NFL","Sky Sports Cricket"):
            self.assertNotIn(name, editions)

    def test_international_football_coverage(self):
        rows = json.loads(Path("assets/guide_targets.json").read_text(encoding="utf8"))
        regions = {name: codes.split() for name, codes, *_ in rows}
        for station, country in [("Arena Sport 1","sk"), ("DAZN 3","gb"),
                                 ("beIN Sports Xtra 5","qa"), ("Sky Sport Max","it")]:
            self.assertIn(country, regions[station])
        self.assertTrue(all(len(codes) == len(set(codes)) for codes in regions.values()))
