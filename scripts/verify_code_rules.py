#!/usr/bin/env python3
import argparse
import os
import re
import subprocess
import sys

EMOJI_PATTERN = re.compile(r'[\U00010000-\U0010ffff]')
INLINE_FQN_PATTERN = re.compile(r'(?<!\.)\b(?:androidx\.compose\.|com\.fidluc\.)[A-Za-z0-9_.]+')
STRING_LITERAL_PATTERN = re.compile(r'"(?:\\.|[^"\\])*"')
BLOCK_COMMENT_PATTERN = re.compile(r'/\*.*?\*/')
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOURCE_ROOT = os.path.join(REPO_ROOT, "app", "src")


def is_ignorable_kt_line(trimmed):
    return (
        not trimmed
        or trimmed.startswith("package ")
        or trimmed.startswith("import ")
        or trimmed.startswith("//")
        or trimmed.startswith("/*")
        or trimmed.startswith("*")
        or trimmed.startswith("@file:")
    )


def strip_kt_literals_and_inline_comments(line):
    cleaned = STRING_LITERAL_PATTERN.sub('""', line)
    cleaned = BLOCK_COMMENT_PATTERN.sub('', cleaned)
    comment_idx = cleaned.find("//")
    if comment_idx >= 0:
        cleaned = cleaned[:comment_idx]
    return cleaned


def check_file(filepath):
    errors = []
    fqn_warnings = []
    in_header = True
    in_file_annotation = False

    with open(filepath, "r", encoding="utf-8", errors="ignore") as fp:
        for idx, line in enumerate(fp, 1):
            # Check for emojis
            matches = EMOJI_PATTERN.findall(line)
            if matches:
                errors.append(f"Line {idx}: Found emoji {matches}")

            # Check for inline imports and inline FQNs in Kotlin files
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
                elif not is_ignorable_kt_line(trimmed):
                    in_header = False
                    code_only = strip_kt_literals_and_inline_comments(line)
                    fqn_match = INLINE_FQN_PATTERN.search(code_only)
                    if fqn_match:
                        fqn_warnings.append(
                            f"Line {idx}: Inline FQN found '{fqn_match.group(0)}'"
                        )

    return errors, fqn_warnings


def collect_new_inline_fqn_violations():
    violations = []
    # Check added lines in tracked files vs HEAD
    diff_proc = subprocess.run(
        ["git", "diff", "-U0", "HEAD", "--", "app/src/"],
        cwd=REPO_ROOT,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="ignore",
        check=False,
    )
    if diff_proc.returncode == 0:
        current_file = None
        new_line_no = 0
        in_file_annotation = False
        in_block_comment = False
        for raw_line in diff_proc.stdout.splitlines():
            if raw_line.startswith("+++ b/"):
                current_file = raw_line[6:]
                in_file_annotation = False
                in_block_comment = False
            elif raw_line.startswith("@@ "):
                m = re.search(r'\+(\d+)', raw_line)
                new_line_no = int(m.group(1)) if m else 0
                in_file_annotation = False
                in_block_comment = False
            elif raw_line.startswith("+") and not raw_line.startswith("+++"):
                if current_file and current_file.endswith(".kt"):
                    content = raw_line[1:]
                    trimmed = content.strip()
                    if in_file_annotation:
                        if ")" in trimmed:
                            in_file_annotation = False
                    elif in_block_comment:
                        if "*/" in trimmed:
                            in_block_comment = False
                    elif trimmed.startswith("@file:"):
                        if "(" in trimmed and ")" not in trimmed:
                            in_file_annotation = True
                    elif trimmed.startswith("/*") and "*/" not in trimmed:
                        in_block_comment = True
                    elif not is_ignorable_kt_line(trimmed):
                        code_only = strip_kt_literals_and_inline_comments(content)
                        fqn_match = INLINE_FQN_PATTERN.search(code_only)
                        if fqn_match:
                            violations.append(
                                (current_file, new_line_no, fqn_match.group(0))
                            )
                new_line_no += 1

    # Check untracked new Kotlin files under app/src/
    untracked_proc = subprocess.run(
        ["git", "ls-files", "--others", "--exclude-standard", "--", "app/src/"],
        cwd=REPO_ROOT,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="ignore",
        check=False,
    )
    if untracked_proc.returncode == 0:
        for rel_file in untracked_proc.stdout.splitlines():
            if not rel_file.endswith(".kt"):
                continue
            full_path = os.path.join(REPO_ROOT, rel_file)
            if not os.path.isfile(full_path):
                continue
            in_file_annotation = False
            in_block_comment = False
            with open(full_path, "r", encoding="utf-8", errors="ignore") as fp:
                for idx, line in enumerate(fp, 1):
                    trimmed = line.strip()
                    if in_file_annotation:
                        if ")" in trimmed:
                            in_file_annotation = False
                        continue
                    if in_block_comment:
                        if "*/" in trimmed:
                            in_block_comment = False
                        continue
                    if trimmed.startswith("@file:"):
                        if "(" in trimmed and ")" not in trimmed:
                            in_file_annotation = True
                        continue
                    if trimmed.startswith("/*") and "*/" not in trimmed:
                        in_block_comment = True
                        continue
                    if not is_ignorable_kt_line(trimmed):
                        code_only = strip_kt_literals_and_inline_comments(line)
                        fqn_match = INLINE_FQN_PATTERN.search(code_only)
                        if fqn_match:
                            violations.append((rel_file, idx, fqn_match.group(0)))

    return violations


def main():
    parser = argparse.ArgumentParser(description="Verify repository code rules.")
    parser.add_argument(
        "--strict-fqn",
        action="store_true",
        help="Fail on all inline FQNs across the entire repo, not only newly added lines.",
    )
    args = parser.parse_args()

    print(f"Scanning source files under: {SOURCE_ROOT}")
    total_files = 0
    total_violations = 0
    total_fqn_warnings = 0

    for root, _, files in os.walk(SOURCE_ROOT):
        for file in files:
            if file.endswith((".kt", ".xml", ".gradle.kts")):
                total_files += 1
                full_path = os.path.join(root, file)
                file_errors, file_fqn_warnings = check_file(full_path)
                rel_path = os.path.relpath(full_path, SOURCE_ROOT)

                if args.strict_fqn and file_fqn_warnings:
                    file_errors.extend(file_fqn_warnings)
                else:
                    total_fqn_warnings += len(file_fqn_warnings)

                if file_errors:
                    total_violations += len(file_errors)
                    print(f"\n[VIOLATION] {rel_path}:")
                    for err in file_errors:
                        print(f"  - {err}")

    if not args.strict_fqn:
        new_fqn_violations = collect_new_inline_fqn_violations()
        if new_fqn_violations:
            total_violations += len(new_fqn_violations)
            print("\n[VIOLATION] Newly added inline FQNs in diff/untracked files:")
            for rel_file, line_no, fqn in new_fqn_violations:
                print(f"  - {rel_file}:{line_no}: Inline FQN found '{fqn}'")

    print("\n" + "=" * 50)
    if total_violations == 0:
        warn_suffix = (
            f" (WARN: {total_fqn_warnings} legacy inline FQNs outside new diff lines; use --strict-fqn to list/fail all)"
            if not args.strict_fqn and total_fqn_warnings > 0
            else ""
        )
        print(
            f"PASS: Scanned {total_files} files. ZERO emojis, ZERO inline imports, and ZERO new inline FQNs.{warn_suffix}"
        )
        sys.exit(0)
    else:
        print(f"FAIL: Found {total_violations} violations across {total_files} files.")
        sys.exit(1)


if __name__ == "__main__":
    main()
