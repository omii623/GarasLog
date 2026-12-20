"""Kover (JaCoCo formátumú) XML jelentésből Markdown összefoglaló a CI futás oldalára.

Használat: python coverage_summary.py app/build/reports/kover/reportDebug.xml >> "$GITHUB_STEP_SUMMARY"
"""
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict

ROOT = "io/github/omii623/garaslog/"


def lines(counters):
    for c in counters:
        if c.get("type") == "LINE":
            covered = int(c.get("covered"))
            return covered, covered + int(c.get("missed"))
    return 0, 0


def pct(covered, total):
    return f"{100 * covered / total:.1f}%" if total else "–"


def main(path):
    sys.stdout.reconfigure(encoding="utf-8")
    report = ET.parse(path).getroot()
    groups = defaultdict(lambda: [0, 0])
    for package in report.findall("package"):
        name = package.get("name")
        rest = name[len(ROOT):] if name.startswith(ROOT) else ("" if name == ROOT.rstrip("/") else name)
        group = "/".join(rest.split("/")[:2]) or "(gyökér)"
        covered, total = lines(package.findall("counter"))
        groups[group][0] += covered
        groups[group][1] += total
    covered, total = lines(report.findall("counter"))

    print("### Lefedettség (unit tesztek)")
    print()
    print(f"**Összesen: {pct(covered, total)}** ({covered} / {total} sor)")
    print()
    print("A műszeres tesztek (emulátor) ebbe nem számítanak bele.")
    print()
    print("| Csomag | Sorok | Lefedettség |")
    print("|---|---:|---:|")
    for group, (c, t) in sorted(groups.items()):
        print(f"| `{group}` | {c} / {t} | {pct(c, t)} |")


if __name__ == "__main__":
    main(sys.argv[1])
