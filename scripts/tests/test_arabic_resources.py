"""The Arabic resources keep up with the English source strings: every string a screen can show has
an Arabic line, unless the source marks it untranslatable (a brand, a command, a format). Guards the
launcher's Arabic and the TV curtain's, both of which are read on the TV itself.
Run: python3 -m unittest discover -s scripts/tests"""
import os
import re
import unittest
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
# The two modules whose Arabic is shown on the TV and whose sources live outside :app.
MODULES = [
    "third_party/cleanyourtv/launcher/app",
    "tv/curtain",
    "tv/score",
]


def strings(module, locale):
    path = os.path.join(ROOT, module, "src", "main", "res", "values" + locale, "strings.xml")
    if not os.path.exists(path):
        return None
    return ET.parse(path).getroot().findall("string")


def names(nodes):
    return {n.get("name") for n in nodes if n.get("name")}


class Arabic(unittest.TestCase):
    def test_every_translatable_string_has_arabic(self):
        for module in MODULES:
            with self.subTest(module=module):
                source = strings(module, "")
                self.assertIsNotNone(source, module + " has no default strings.xml")
                arabic = strings(module, "-ar")
                self.assertIsNotNone(arabic, module + " has no values-ar/strings.xml")
                wanted = {n.get("name") for n in source if n.get("translatable") != "false"}
                missing = sorted(wanted - names(arabic))
                self.assertEqual([], missing, module + " is missing Arabic for " + ", ".join(missing))

    def test_arabic_has_no_empty_line(self):
        for module in MODULES:
            for node in strings(module, "-ar") or []:
                with self.subTest(module=module, string=node.get("name")):
                    self.assertTrue((node.text or "").strip(), node.get("name") + " is empty")

    def test_arabic_keeps_every_argument(self):
        arg = re.compile(r"%\d+\$[sd]")
        for module in MODULES:
            source = {n.get("name"): (n.text or "") for n in strings(module, "")}
            for node in strings(module, "-ar") or []:
                with self.subTest(module=module, string=node.get("name")):
                    self.assertEqual(sorted(arg.findall(source.get(node.get("name"), ""))),
                                     sorted(arg.findall(node.text or "")),
                                     node.get("name") + " takes different arguments in Arabic")


if __name__ == "__main__":
    unittest.main()
