import importlib.util
import os
import pathlib
import tempfile
import unittest

SCRIPT = pathlib.Path(__file__).resolve().parents[1] / "ci-name-failures.py"
spec = importlib.util.spec_from_file_location("ci_name_failures", SCRIPT)
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)


class NameFailuresTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = self.tmp.name

    def write(self, relative, text):
        path = pathlib.Path(self.root, relative)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text)

    def test_names_failing_tests(self):
        self.write("core/x/build/test-results/test/TEST-a.B.xml", """<?xml version="1.0"?>
<testsuite name="a.B" tests="2" failures="1">
  <testcase classname="a.B" name="works"/>
  <testcase classname="a.B" name="breaks">
    <failure message="expected 1 but was 2">stack</failure>
  </testcase>
</testsuite>""")
        self.assertEqual(
            [("a.B", "breaks", "expected 1 but was 2")],
            mod.failing_tests(self.root),
        )

    def test_names_lint_errors_only(self):
        self.write("app/build/reports/lint-results-debug.xml", """<?xml version="1.0"?>
<issues>
  <issue id="HardcodedText" severity="Warning" message="warn">
    <location file="A.kt" line="3"/>
  </issue>
  <issue id="MissingPermission" severity="Error" message="no permission">
    <location file="B.kt" line="7"/>
  </issue>
</issues>""")
        self.assertEqual(
            [("B.kt", "7", "MissingPermission", "no permission")],
            mod.lint_errors(self.root),
        )

    def test_empty_reports_name_nothing(self):
        self.assertEqual([], mod.failing_tests(self.root))
        self.assertEqual([], mod.lint_errors(self.root))


if __name__ == "__main__":
    unittest.main()
