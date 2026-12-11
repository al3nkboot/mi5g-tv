#!/usr/bin/env python3
"""Name what failed in `./gradlew check`, as GitHub annotations.

Job logs need admin rights, so a red check used to be a mystery to everyone
else. This runs only on failure (see .github/workflows/pr.yml) and turns the
JUnit and lint XML reports Gradle already wrote into ::error annotations,
which are public on the check run. It never fails the job itself.
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET


def escape(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def failing_tests(root="."):
    """(classname, name, first message line) for every failed/errored testcase."""
    out = []
    pattern = os.path.join(root, "**", "build", "test-results", "**", "TEST-*.xml")
    for path in sorted(glob.glob(pattern, recursive=True)):
        try:
            suite = ET.parse(path).getroot()
        except ET.ParseError:
            continue
        for case in suite.iter("testcase"):
            for node in list(case.iter("failure")) + list(case.iter("error")):
                message = (node.get("message") or node.text or "").strip()
                first = message.splitlines()[0][:300] if message else ""
                out.append((case.get("classname", "?"), case.get("name", "?"), first))
    return out


def lint_errors(root="."):
    """(file, line, issue id, message) for error/fatal lint issues."""
    out = []
    pattern = os.path.join(root, "**", "build", "reports", "lint-results*.xml")
    for path in sorted(glob.glob(pattern, recursive=True)):
        try:
            issues = ET.parse(path).getroot()
        except ET.ParseError:
            continue
        for issue in issues.iter("issue"):
            if issue.get("severity") not in ("Error", "Fatal"):
                continue
            location = issue.find("location")
            out.append((
                location.get("file", "?") if location is not None else "?",
                location.get("line", "?") if location is not None else "?",
                issue.get("id", "?"),
                (issue.get("message") or "")[:300],
            ))
    return out


def main():
    tests = failing_tests()
    for classname, name, first in tests:
        print(f"::error title=Failing test::{escape(f'{classname}.{name} — {first}')}")
    lints = lint_errors()
    for file, line, issue_id, message in lints:
        print(f"::error title=Lint {escape(issue_id)}::{escape(f'{file}:{line} — {message}')}")
    if not tests and not lints:
        print("::error title=check failed::No failing unit test or lint error in the reports; "
              "the failure is in module rules, a pin check, or compilation. See the job log.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
