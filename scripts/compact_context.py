#!/usr/bin/env python3
"""
Compact reader & indexer for context.md.
Helps AI assistants and developers read only the relevant parts of context.md
without loading the entire ~62KB file into context.

Usage:
  python scripts/compact_context.py --toc
  python scripts/compact_context.py --doc feature --toc
  python scripts/compact_context.py --doc ui --summary
  python scripts/compact_context.py --doc context --section 2
  python scripts/compact_context.py --doc feature --search "Portfolio"
"""

import argparse
import os
import re
import sys
from pathlib import Path


ROOT_DIR = Path(__file__).resolve().parent.parent
DOC_MAP = {
    "context": ROOT_DIR / "context.md",
    "feature": ROOT_DIR / "FEATURE_MAP.md",
    "ui": ROOT_DIR / "UI_SCREEN_MAP.md",
}


def parse_sections(lines: list[str]) -> list[dict]:
    """Parse markdown into top-level (##) and sub-level (###) sections."""
    sections = []
    current = None
    for idx, line in enumerate(lines, start=1):
        m = re.match(r"^(#{1,3})\s+(.*)", line)
        if m:
            level = len(m.group(1))
            title = m.group(2).strip()
            if level <= 2:
                if current:
                    current["end"] = idx - 1
                    sections.append(current)
                current = {
                    "level": level,
                    "title": title,
                    "start": idx,
                    "end": len(lines),
                    "subs": [],
                }
            elif level == 3 and current:
                current["subs"].append({"title": title, "line": idx})
    if current:
        current["end"] = len(lines)
        sections.append(current)
    return sections


def cmd_toc(sections: list[dict], lines: list[str], doc_name: str) -> None:
    print(f"{doc_name} ({len(lines)} lines, {sum(len(l) for l in lines)} chars)\n")
    for i, sec in enumerate(sections):
        line_count = sec["end"] - sec["start"] + 1
        print(f"[{i}] L{sec['start']}-L{sec['end']} ({line_count}L): {sec['title']}")
        for sub in sec["subs"]:
            print(f"      L{sub['line']}: {sub['title']}")


def cmd_section(sections: list[dict], lines: list[str], queries: list[str]) -> None:
    matched = []
    for q in queries:
        q_low = q.lower()
        for i, sec in enumerate(sections):
            if (q.isdigit() and int(q) == i) or q_low in sec["title"].lower():
                if sec not in matched:
                    matched.append(sec)
    if not matched:
        print(f"No section matched: {', '.join(queries)}", file=sys.stderr)
        sys.exit(1)
    for sec in matched:
        print(f"=== {sec['title']} (L{sec['start']}-L{sec['end']}) ===")
        print("".join(lines[sec["start"] - 1 : sec["end"]]))


def cmd_search(sections: list[dict], lines: list[str], keyword: str) -> None:
    kw_low = keyword.lower()
    hits = 0
    for idx, line in enumerate(lines, start=1):
        if kw_low in line.lower():
            sec_title = next(
                (s["title"] for s in sections if s["start"] <= idx <= s["end"]),
                "Unknown",
            )
            print(f"L{idx} [{sec_title}]: {line.rstrip()}")
            hits += 1
    print(f"\nTotal matches: {hits}")


def cmd_summary(sections: list[dict], lines: list[str], doc_name: str, max_bullets: int = 5) -> None:
    print(f"# Compact Summary of {doc_name} ({len(lines)} lines)\n")
    for sec in sections:
        print(f"## {sec['title']} (L{sec['start']}-L{sec['end']})")
        bullets = []
        for line in lines[sec["start"] : sec["end"]]:
            stripped = line.strip()
            if stripped.startswith(("- ", "* ", "1. ", "### ")):
                bullets.append(stripped[:140])
                if len(bullets) >= max_bullets:
                    break
        for b in bullets:
            print(f"  {b}")
        if not bullets:
            # Fallback: first non-empty line
            for line in lines[sec["start"] : sec["end"]]:
                if line.strip():
                    print(f"  {line.strip()[:140]}")
                    break
        print()


def main() -> None:
    parser = argparse.ArgumentParser(description="Compact reader for project documentation")
    parser.add_argument(
        "--doc",
        choices=list(DOC_MAP.keys()),
        default="context",
        help="Target doc: context (context.md), feature (FEATURE_MAP.md), ui (UI_SCREEN_MAP.md)",
    )
    parser.add_argument("--file", type=Path, default=None, help="Explicit path to a markdown file (overrides --doc)")
    parser.add_argument("--toc", action="store_true", help="Show table of contents with line ranges")
    parser.add_argument("--section", nargs="+", help="Print section(s) by index or title substring")
    parser.add_argument("--search", help="Search keyword across the document")
    parser.add_argument("--summary", action="store_true", help="Print compact bullet summary per section")
    args = parser.parse_args()

    target_file = args.file if args.file is not None else DOC_MAP[args.doc]

    if not target_file.exists():
        print(f"File not found: {target_file}", file=sys.stderr)
        sys.exit(1)

    with target_file.open("r", encoding="utf-8") as f:
        lines = f.readlines()

    sections = parse_sections(lines)
    doc_name = target_file.name

    if args.section:
        cmd_section(sections, lines, args.section)
    elif args.search:
        cmd_search(sections, lines, args.search)
    elif args.summary:
        cmd_summary(sections, lines, doc_name)
    else:
        cmd_toc(sections, lines, doc_name)


if __name__ == "__main__":
    main()
