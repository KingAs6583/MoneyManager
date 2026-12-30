#!/usr/bin/env python3
import argparse
import os
import re
import subprocess
import sys

EMOJI_PATTERN = re.compile(r'[\U00010000-\U0010ffff]')
INLINE_FQN_PATTERN = re.compile(r'(?<!\.)\b(?:androidx\.compose\.|com\.fidluc\.)[A-Za-z0-9_.]+')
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


def advance_kt_state(
    line,
    in_file_annotation,
    in_block_comment,
    in_raw_string,
    template_stack=None,
):
    """Return (code_only, in_file_annotation, in_block_comment, in_raw_string, template_stack)."""
    if template_stack is None:
        template_stack = []
    trimmed = line.strip()
    if in_file_annotation:
        if ")" in trimmed:
            in_file_annotation = False
        return "", in_file_annotation, in_block_comment, in_raw_string, template_stack

    if not in_block_comment and not in_raw_string and not template_stack and trimmed.startswith("@file:"):
        if "(" in trimmed and ")" not in trimmed:
            in_file_annotation = True
        return "", in_file_annotation, in_block_comment, in_raw_string, template_stack

    out = []
    i = 0
    n = len(line)
    in_string = False
    while i < n:
        if in_block_comment:
            end = line.find("*/", i)
            if end < 0:
                return "".join(out), in_file_annotation, True, in_raw_string, template_stack
            i = end + 2
            in_block_comment = False
            continue
        if in_raw_string:
            tpl = line.find("${", i)
            end = line.find('"""', i)
            if tpl >= 0 and (end < 0 or tpl < end):
                in_raw_string = False
                template_stack.append([1, True])
                out.append(" ")
                i = tpl + 2
                continue
            if end < 0:
                return "".join(out), in_file_annotation, in_block_comment, True, template_stack
            # Consume the entire contiguous closing quote run (e.g. """value"""").
            i = end + 3
            while i < n and line[i] == '"':
                i += 1
            in_raw_string = False
            continue
        if in_string:
            ch = line[i]
            if ch == "\\" and i + 1 < n:
                i += 2
                continue
            if ch == "$" and i + 1 < n and line[i + 1] == "{":
                in_string = False
                template_stack.append([1, False])
                out.append(" ")
                i += 2
                continue
            if ch == '"':
                in_string = False
                out.append('"')
            i += 1
            continue
        if template_stack:
            ch = line[i]
            if ch == "{":
                template_stack[-1][0] += 1
                out.append(ch)
                i += 1
                continue
            if ch == "}":
                template_stack[-1][0] -= 1
                out.append(" ")
                i += 1
                if template_stack[-1][0] == 0:
                    _, returns_to_raw = template_stack.pop()
                    if returns_to_raw:
                        in_raw_string = True
                    else:
                        in_string = True
                continue
        if line.startswith("//", i):
            break
        if line.startswith("/*", i):
            in_block_comment = True
            i += 2
            continue
        if line.startswith('"""', i):
            in_raw_string = True
            out.append('""')
            i += 3
            continue
        if line[i] == "'":
            # Skip Kotlin character literals (e.g. '"', '\'', '\u0022') so they don't open strings.
            out.append("''")
            i += 1
            if i < n and line[i] == "\\":
                if i + 1 < n and line[i + 1] == "u" and i + 5 < n:
                    i += 6
                else:
                    i += 2
            elif i < n:
                i += 1
            if i < n and line[i] == "'":
                i += 1
            continue
        if line[i] == '"':
            in_string = True
            out.append('"')
            i += 1
            continue
        out.append(line[i])
        i += 1

    return "".join(out), in_file_annotation, in_block_comment, in_raw_string, template_stack


def check_file(filepath):
    errors = []
    fqn_warnings = []
    in_header = True
    in_file_annotation = False
    in_block_comment = False
    in_raw_string = False
    template_stack = []

    with open(filepath, "r", encoding="utf-8", errors="ignore") as fp:
        for idx, line in enumerate(fp, 1):
            # Check for emojis
            matches = EMOJI_PATTERN.findall(line)
            if matches:
                errors.append(f"Line {idx}: Found emoji {matches}")

            # Check for inline imports and inline FQNs in Kotlin files
            if filepath.endswith(".kt"):
                code_only, in_file_annotation, in_block_comment, in_raw_string, template_stack = advance_kt_state(
                    line, in_file_annotation, in_block_comment, in_raw_string, template_stack
                )
                trimmed_code = code_only.strip()
                if not trimmed_code:
                    continue
                if trimmed_code.startswith("import ") and not in_header:
                    errors.append(f"Line {idx}: Inline import found '{trimmed_code}'")
                elif not is_ignorable_kt_line(trimmed_code):
                    in_header = False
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
    if diff_proc.returncode != 0:
        raise RuntimeError(
            f"git diff failed (exit {diff_proc.returncode}): {diff_proc.stderr.strip()}"
        )
    added_lines_by_file = {}
    current_file = None
    new_line_no = 0
    for raw_line in diff_proc.stdout.splitlines():
        if raw_line.startswith("+++ b/"):
            current_file = raw_line[6:]
        elif raw_line.startswith("@@ "):
            m = re.search(r'\+(\d+)', raw_line)
            new_line_no = int(m.group(1)) if m else 0
        elif raw_line.startswith("+") and not raw_line.startswith("+++"):
            if current_file and current_file.endswith(".kt"):
                added_lines_by_file.setdefault(current_file, set()).add(new_line_no)
            new_line_no += 1

    # Determine lexer state from the complete file so block comments and raw strings stay accurate.
    for rel_file, added_set in added_lines_by_file.items():
        full_path = os.path.join(REPO_ROOT, rel_file)
        if not os.path.isfile(full_path):
            continue
        in_file_annotation = False
        in_block_comment = False
        in_raw_string = False
        template_stack = []
        with open(full_path, "r", encoding="utf-8", errors="ignore") as fp:
            for idx, line in enumerate(fp, 1):
                code_only, in_file_annotation, in_block_comment, in_raw_string, template_stack = advance_kt_state(
                    line, in_file_annotation, in_block_comment, in_raw_string, template_stack
                )
                if idx not in added_set:
                    continue
                trimmed_code = code_only.strip()
                if trimmed_code and not is_ignorable_kt_line(trimmed_code):
                    fqn_match = INLINE_FQN_PATTERN.search(code_only)
                    if fqn_match:
                        violations.append((rel_file, idx, fqn_match.group(0)))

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
    if untracked_proc.returncode != 0:
        raise RuntimeError(
            f"git ls-files failed (exit {untracked_proc.returncode}): {untracked_proc.stderr.strip()}"
        )
    for rel_file in untracked_proc.stdout.splitlines():
        if not rel_file.endswith(".kt"):
            continue
        full_path = os.path.join(REPO_ROOT, rel_file)
        if not os.path.isfile(full_path):
            continue
        in_file_annotation = False
        in_block_comment = False
        in_raw_string = False
        template_stack = []
        with open(full_path, "r", encoding="utf-8", errors="ignore") as fp:
            for idx, line in enumerate(fp, 1):
                code_only, in_file_annotation, in_block_comment, in_raw_string, template_stack = advance_kt_state(
                    line, in_file_annotation, in_block_comment, in_raw_string, template_stack
                )
                trimmed_code = code_only.strip()
                if trimmed_code and not is_ignorable_kt_line(trimmed_code):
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
        scope_suffix = (
            ""
            if args.strict_fqn
            else " (default scope: uncommitted diff vs HEAD + untracked files)"
        )
        print(
            f"PASS: Scanned {total_files} files. ZERO emojis, ZERO inline imports, and ZERO new inline FQNs.{scope_suffix}{warn_suffix}"
        )
        sys.exit(0)
    else:
        print(f"FAIL: Found {total_violations} violations across {total_files} files.")
        sys.exit(1)


if __name__ == "__main__":
    main()
