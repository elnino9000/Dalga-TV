import json
from pathlib import Path
import unittest
from tools.guide_aliases import norm

class GuideAliases(unittest.TestCase):
    def test_regions(self):
        stations = {row[0] for row in json.loads(Path('assets/stations.json').read_text())}
        aliases = json.loads(Path('assets/guide_aliases.json').read_text())
        seen = set()
        self.assertTrue(aliases)
        for tvg, *labels in aliases:
            self.assertIn(tvg, stations)
            for label in labels:
                key = tvg.rsplit('.', 1)[1], norm(label)
                self.assertNotIn(key, seen)
                seen.add(key)

    def test_catalogs(self):
        urls = json.loads(Path('assets/sources.json').read_text())['catalogs']
        self.assertEqual(84, len(set(urls)))
        self.assertEqual(len(urls), len(set(urls)))
        for url in urls:
            self.assertRegex(url, r'^https://[A-Za-z0-9.-]+[.][a-zA-Z]{2,}/[a-zA-Z0-9._/-]*$')
