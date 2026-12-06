"""Run a named verification suite and retain its actual exit status and evidence.

Set FYP_NODE and FYP_JAVA when those executables are not on PATH. This runner
never reads local secret files or records environment variables.
"""
import argparse
import datetime as dt
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]


def utc_now():
    return dt.datetime.now(dt.timezone.utc).isoformat()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("suite", choices=["android-coverage", "android-quality", "android-isolated-build", "web-unit", "web-types", "web-lint", "web-blackbox", "lambda-unit"])
    parser.add_argument("--output", default=".tmp/fyp-testing/2026-12-05")
    args = parser.parse_args()
    evidence = (ROOT / args.output).resolve()
    if not evidence.is_relative_to(ROOT):
        parser.error("Evidence output must remain inside this repository")
    attempt = 1
    while (evidence / f"{args.suite}-{attempt:02d}").exists():
        attempt += 1
    destination = evidence / f"{args.suite}-{attempt:02d}"
    destination.mkdir(parents=True)
    node = os.environ.get("FYP_NODE") or shutil.which("node") or "node"
    java = os.environ.get("FYP_JAVA") or shutil.which("java") or "java"
    gradle = [java, "-classpath", "gradle/wrapper/gradle-wrapper.jar", "org.gradle.wrapper.GradleWrapperMain"]
    commands = {
        "android-coverage": (ROOT, gradle + ["-I", "tools/fyp-testing/coverage.init.gradle", ":app:createDebugUnitTestCoverageReport", ":wear:createDebugUnitTestCoverageReport", "--console=plain"]),
        "android-quality": (ROOT, gradle + [":app:assembleRelease", ":wear:assembleRelease", ":app:lintDebug", ":wear:lintDebug", "--console=plain"]),
        "android-isolated-build": (ROOT, gradle + [":app:assembleDebug", ":app:assembleDebugAndroidTest", ":wear:assembleDebug", ":wear:assembleDebugAndroidTest", "-PsecurityTestBuild=true", "--console=plain"]),
        "web-unit": (ROOT / "web", [node, "node_modules/vitest/vitest.mjs", "run", "--maxWorkers=2", "--reporter=default", "--reporter=json", f"--outputFile={destination / 'vitest.json'}"]),
        "web-types": (ROOT / "web", [node, "node_modules/typescript/bin/tsc", "--noEmit"]),
        "web-lint": (ROOT / "web", [node, "node_modules/eslint/bin/eslint.js", "."]),
        "web-blackbox": (ROOT / "web", [node, "node_modules/@playwright/test/cli.js", "test", "--config=playwright.fyp.config.ts", "--workers=2"]),
        "lambda-unit": (ROOT, [sys.executable, "-m", "unittest", "discover", "-s", "web/infra/aws/tests", "-v"]),
    }
    cwd, command = commands[args.suite]
    record = {
        "suite": args.suite,
        "attempt": attempt,
        "started_utc": utc_now(),
        "commit": subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip(),
        "dirty_paths": subprocess.check_output(["git", "status", "--porcelain"], cwd=ROOT, text=True).splitlines(),
        "command": command,
        "working_directory": str(cwd),
    }
    env = os.environ.copy()
    env["FYP_EVIDENCE_DIR"] = str(destination)
    env["NO_COLOR"] = "1"
    env["PYTHONIOENCODING"] = "utf-8"
    print(f"Running {args.suite}; raw evidence: {destination}", flush=True)
    try:
        with (destination / "console.txt").open("w", encoding="utf-8") as log:
            result = subprocess.run(command, cwd=cwd, env=env, stdout=log, stderr=subprocess.STDOUT)
        record["exit_code"] = result.returncode
    except OSError as error:
        record["exit_code"] = 127
        (destination / "console.txt").write_text(str(error), encoding="utf-8")
    record["finished_utc"] = utc_now()
    if args.suite == "android-coverage":
        for module in ["app", "wear"]:
            for source, name in [(ROOT / module / "build/test-results/testDebugUnitTest", "junit"), (ROOT / module / "build/reports/coverage", "coverage")]:
                if source.exists():
                    shutil.copytree(source, destination / module / name)
    if args.suite == "android-quality":
        for module in ["app", "wear"]:
            for source in (ROOT / module / "build/reports").glob("lint-results-debug.*"):
                target = destination / module / source.name
                target.parent.mkdir(exist_ok=True)
                shutil.copy2(source, target)
    record["files"] = [{"path": str(path.relative_to(destination)).replace("\\", "/"), "sha256": hashlib.sha256(path.read_bytes()).hexdigest(), "bytes": path.stat().st_size} for path in sorted(destination.rglob("*")) if path.is_file()]
    (destination / "run.json").write_text(json.dumps(record, indent=2), encoding="utf-8")
    print(f"{args.suite}: exit {record['exit_code']}", flush=True)
    print((destination / "console.txt").read_text(encoding="utf-8", errors="replace")[-6000:], flush=True)
    return record["exit_code"]


if __name__ == "__main__":
    sys.exit(main())
