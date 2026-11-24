#!/usr/bin/env python3
"""
Fails the build when an instrumented test was skipped.

The instrumented suite calls `assumeTrue` when the Firebase emulator bridge is missing
(see E2eSupport.requireEmulatorBridge). A skipped test reports as OK, so a run with no
emulator looks identical to a passing run: "OK (18 tests)" with 18 skipped. That is the
worst possible CI failure mode, because it is a green build that proved nothing.

This reads the JUnit XML that `connectedDebugAndroidTest` writes and fails on any skip, on
any failure, and on a missing report (which means the task never ran).

Usage:  python3 scripts/check_no_skipped_tests.py [results-dir]
"""

import glob
import sys
import xml.etree.ElementTree as ET

DEFAULT_DIR = "app/build/outputs/androidTest-results/connected"


def main() -> int:
    results_dir = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_DIR
    files = glob.glob(f"{results_dir}/**/*.xml", recursive=True)
    if not files:
        print(f"FAIL: no instrumented result XML under {results_dir}. The task did not run.")
        return 1

    tests = failures = errors = skipped = 0
    skipped_names = []
    for path in files:
        root = ET.parse(path).getroot()
        for case in root.iter("testcase"):
            tests += 1
            name = f"{case.get('classname', '')}.{case.get('name', '')}"
            if case.find("skipped") is not None:
                skipped += 1
                skipped_names.append(name)
            if case.find("failure") is not None:
                failures += 1
            if case.find("error") is not None:
                errors += 1

    print(f"instrumented: {tests} run, {failures} failed, {errors} errored, {skipped} skipped")

    if skipped:
        # Name them: a skip is almost always a missing emulator bridge, and the fix is the
        # same every time, so the message says so rather than making the reader dig.
        print("FAIL: skipped tests mean the emulator bridge was not up, so nothing was verified:")
        for name in skipped_names:
            print(f"  - {name}")
        print(
            "Start the Firebase emulators and bridge them before the suite:\n"
            "  firebase emulators:start --only auth,firestore --project <id>\n"
            "  adb reverse tcp:9099 tcp:9099 && adb reverse tcp:8080 tcp:8080"
        )
        return 1

    if failures or errors:
        print(f"FAIL: {failures} failure(s), {errors} error(s)")
        return 1

    if tests == 0:
        print("FAIL: the report contains no tests")
        return 1

    print("OK: every instrumented test ran and passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())