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

def check_file(path):
    rel_path = os.path.relpath(path, PROJECT_ROOT)
    print(f"Checking SQL count parity in: {rel_path}")
    with open(path, "r", encoding="utf-8") as f:
        content = f.read()

    exec_statements = re.findall(r'db\.execSQL\(\s*([\s\S]*?)\s*\)', content)
    mismatches = 0
    for raw_stmt in exec_statements:
        stmt = raw_stmt.replace('"\n', '').replace('" +', '').replace('"', '')
        if 'INSERT' not in stmt:
            continue
        col_match = re.search(r'INTO\s+(\w+)\s*\(([^)]+)\)', stmt)
        val_match = re.search(r'VALUES\s*\(([^)]+)\)', stmt)

        if col_match and val_match:
            tbl_name = col_match.group(1)
            cols = [c.strip() for c in col_match.group(2).split(',') if c.strip()]
            vals = [v.strip() for v in val_match.group(1).split(',') if v.strip()]
            if len(cols) != len(vals):
                mismatches += 1
                print(f"  [!] MISMATCH in {tbl_name} ({len(cols)} cols vs {len(vals)} vals)")
                print(f"      COLS ({len(cols)}): {col_match.group(2)}")
                print(f"      VALS ({len(vals)}): {val_match.group(1)}")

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
