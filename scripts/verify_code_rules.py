#!/usr/bin/env python3
import os
import re
import sys

EMOJI_PATTERN = re.compile(r'[\U00010000-\U0010ffff]')
SOURCE_ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "app", "src")

def check_file(filepath):
    errors = []
    in_header = True
    in_file_annotation = False
    
    with open(filepath, "r", encoding="utf-8", errors="ignore") as fp:
        for idx, line in enumerate(fp, 1):
            # Check for emojis
            matches = EMOJI_PATTERN.findall(line)
            if matches:
                errors.append(f"Line {idx}: Found emoji {matches}")

            # Check for inline imports in Kotlin files
            if filepath.endswith(".kt"):
                trimmed = line.strip()
                if in_file_annotation:
                    if ")" in trimmed:
                        in_file_annotation = False
                    continue
                if trimmed.startswith("import ") and not in_header:
                    errors.append(f"Line {idx}: Inline import found '{trimmed}'")
                elif trimmed.startswith("@file:"):
                    if "(" in trimmed and ")" not in trimmed:
                        in_file_annotation = True
                elif trimmed and not trimmed.startswith("package ") and not trimmed.startswith("import ") and not trimmed.startswith("//") and not trimmed.startswith("/*") and not trimmed.startswith("*"):
                    in_header = False

    return errors

def main():
    print(f"Scanning source files under: {SOURCE_ROOT}")
    total_files = 0
    total_violations = 0

    for root, _, files in os.walk(SOURCE_ROOT):
        for file in files:
            if file.endswith((".kt", ".xml", ".gradle.kts")):
                total_files += 1
                full_path = os.path.join(root, file)
                file_errors = check_file(full_path)
                if file_errors:
                    total_violations += len(file_errors)
                    rel_path = os.path.relpath(full_path, SOURCE_ROOT)
                    print(f"\n[VIOLATION] {rel_path}:")
                    for err in file_errors:
                        print(f"  - {err}")

    print("\n" + "=" * 50)
    if total_violations == 0:
        print(f"PASS: Scanned {total_files} files. ZERO emojis and ZERO inline imports.")
        sys.exit(0)
    else:
        print(f"FAIL: Found {total_violations} violations across {total_files} files.")
        sys.exit(1)

if __name__ == "__main__":
    main()
