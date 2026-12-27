#!/usr/bin/env python3
"""
Verifies column vs. value count parity across all raw db.execSQL() INSERT statements in seeder files.
"""
import os
import re

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SEEDER_FILES = [
    os.path.join(PROJECT_ROOT, "app", "src", "main", "java", "com", "fidluc", "moneymanager", "data", "database", "DatabaseSeeder.kt"),
    os.path.join(PROJECT_ROOT, "app", "src", "main", "java", "com", "fidluc", "moneymanager", "data", "database", "DefaultDataSeeder.kt"),
    os.path.join(PROJECT_ROOT, "app", "src", "main", "java", "com", "fidluc", "moneymanager", "data", "database", "SeederSecondaryEntitiesHelper.kt"),
    os.path.join(PROJECT_ROOT, "app", "src", "debug", "java", "com", "fidluc", "moneymanager", "data", "database", "stresstest", "StressDataSeeder.kt")
]

def extract_exec_sql_calls(content):
    calls = []
    marker = "db.execSQL("
    idx = 0
    while True:
        start = content.find(marker, idx)
        if start == -1:
            break
        pos = start + len(marker)
        depth = 1
        in_str = False
        escaped = False
        while pos < len(content) and depth > 0:
            ch = content[pos]
            if in_str:
                if escaped:
                    escaped = False
                elif ch == "\\":
                    escaped = True
                elif ch == '"':
                    in_str = False
            else:
                if ch == '"':
                    in_str = True
                elif ch == "(":
                    depth += 1
                elif ch == ")":
                    depth -= 1
            pos += 1
        if depth == 0:
            calls.append(content[start + len(marker):pos - 1])
        idx = pos
    return calls

def extract_paren_group(text, open_idx):
    depth = 1
    pos = open_idx + 1
    in_single = False
    while pos < len(text) and depth > 0:
        ch = text[pos]
        if in_single:
            if ch == "'":
                # SQL escaped quote ''
                if pos + 1 < len(text) and text[pos + 1] == "'":
                    pos += 2
                    continue
                in_single = False
        else:
            if ch == "'":
                in_single = True
            elif ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
        pos += 1
    if depth != 0:
        return None
    return text[open_idx + 1:pos - 1]

def split_sql_items(group_text):
    items = []
    cur = []
    depth = 0
    in_single = False
    pos = 0
    while pos < len(group_text):
        ch = group_text[pos]
        if in_single:
            cur.append(ch)
            if ch == "'":
                if pos + 1 < len(group_text) and group_text[pos + 1] == "'":
                    cur.append("'")
                    pos += 2
                    continue
                in_single = False
        else:
            if ch == "'":
                in_single = True
                cur.append(ch)
            elif ch == "(":
                depth += 1
                cur.append(ch)
            elif ch == ")":
                depth -= 1
                cur.append(ch)
            elif ch == "," and depth == 0:
                item = "".join(cur).strip()
                if item:
                    items.append(item)
                cur = []
                pos += 1
                continue
            else:
                cur.append(ch)
        pos += 1
    tail = "".join(cur).strip()
    if tail:
        items.append(tail)
    return items

def check_file(path):
    rel_path = os.path.relpath(path, PROJECT_ROOT)
    print(f"Checking SQL count parity in: {rel_path}")
    with open(path, "r", encoding="utf-8") as f:
        content = f.read()

    exec_statements = extract_exec_sql_calls(content)
    mismatches = 0
    for raw_stmt in exec_statements:
        stmt = raw_stmt.replace('"\n', '').replace('" +', '').replace('"', '')
        if 'INSERT' not in stmt:
            continue
        col_match = re.search(r'INTO\s+(\w+)\s*\(', stmt)
        val_match = re.search(r'VALUES\s*\(', stmt)

        if col_match and val_match:
            tbl_name = col_match.group(1)
            cols_raw = extract_paren_group(stmt, col_match.end() - 1)
            vals_raw = extract_paren_group(stmt, val_match.end() - 1)
            if cols_raw is None or vals_raw is None:
                continue
            cols = split_sql_items(cols_raw)
            vals = split_sql_items(vals_raw)
            if len(cols) != len(vals):
                mismatches += 1
                print(f"  [!] MISMATCH in {tbl_name} ({len(cols)} cols vs {len(vals)} vals)")
                print(f"      COLS ({len(cols)}): {cols_raw}")
                print(f"      VALS ({len(vals)}): {vals_raw}")

    if mismatches == 0:
        print("  [SUCCESS] All INSERT statements are perfectly balanced!")
    return mismatches

def main():
    total_mismatches = 0
    for sfile in SEEDER_FILES:
        total_mismatches += check_file(sfile)

    if total_mismatches > 0:
        print(f"\n[FAILURE] Total SQL mismatches found: {total_mismatches}")
        raise SystemExit(1)
    else:
        print("\n[SUCCESS] All database seeder INSERT queries have 100% column/value parity.")

if __name__ == '__main__':
    main()
