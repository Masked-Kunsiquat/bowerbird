"""Print a Markdown coverage table from Kover's merged XML report.

Usage: python -I tools/coverage_summary.py build/reports/kover/report.xml

Line coverage in total and per module (core/data, features/journal, ...), for the CI job
summary. It reports only; nothing here fails the build.
"""
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict


def lines(element):
    for counter in element.findall("counter"):
        if counter.get("type") == "LINE":
            return int(counter.get("covered")), int(counter.get("missed"))
    return 0, 0


def percent(covered, missed):
    total = covered + missed
    return f"{100 * covered / total:.1f}%" if total else "n/a"


def module_of(package):
    parts = package.split("/")
    # shared/nano, shared/nano/mlkit and shared/nano/lab: the folder shared/nano/, which is in hangr too.
    if parts[:2] == ["shared", "nano"]:
        return "nano/" + (parts[2] if len(parts) > 2 else "core")
    # shared/base, shared/backup and shared/ui: the folders of that name.
    if parts[:2] in (["shared", "base"], ["shared", "backup"], ["shared", "ui"]):
        return "/".join(parts[:2])
    # com/lattice/<group>/<module>/...: shared has no group.
    if parts[:2] == ["com", "lattice"] and len(parts) > 2:
        return parts[2] if parts[2] == "shared" else "/".join(parts[2:4])
    return package


def main(path):
    root = ET.parse(path).getroot()
    modules = defaultdict(lambda: [0, 0])
    for package in root.findall("package"):
        module = module_of(package.get("name"))
        covered, missed = lines(package)
        modules[module][0] += covered
        modules[module][1] += missed
    covered, missed = lines(root)
    print("### Coverage (JVM tests, lines)")
    print()
    print(f"**Total: {percent(covered, missed)}** ({covered} of {covered + missed} lines)")
    print()
    print("| Module | Lines | Covered |")
    print("|---|---:|---:|")
    for module in sorted(modules):
        c, m = modules[module]
        print(f"| {module} | {c + m} | {percent(c, m)} |")


if __name__ == "__main__":
    main(sys.argv[1])
