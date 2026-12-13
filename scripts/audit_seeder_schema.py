#!/usr/bin/env python3
"""
Audits database seeder files against Room entity definitions.
Ensures non-null entity columns (such as updated_at) are present in all raw SQL INSERT statements.
"""
import os
import re

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENTITY_DIR = os.path.join(PROJECT_ROOT, "app", "src", "main", "java", "com", "fidluc", "moneymanager", "data", "database", "entity")
SEEDER_FILES = [
    os.path.join(PROJECT_ROOT, "app", "src", "main", "java", "com", "fidluc", "moneymanager", "data", "database", "DatabaseSeeder.kt"),
    os.path.join(PROJECT_ROOT, "app", "src", "main", "java", "com", "fidluc", "moneymanager", "data", "database", "DefaultDataSeeder.kt"),
    os.path.join(PROJECT_ROOT, "app", "src", "main", "java", "com", "fidluc", "moneymanager", "data", "database", "SeederSecondaryEntitiesHelper.kt")
]

def audit_schema():
    tables_has_updated_at = set()

    for fname in os.listdir(ENTITY_DIR):
        if not fname.endswith('.kt'):
            continue
        path = os.path.join(ENTITY_DIR, fname)
        with open(path, 'r', encoding='utf-8') as f:
            content = f.read()

        t_match = re.search(r'tableName\s*=\s*"([^"]+)"', content)
        if not t_match:
            continue
        table_name = t_match.group(1)

        if 'updated_at' in content:
            tables_has_updated_at.add(table_name)

    print("Tables requiring updated_at column:")
    for t in sorted(tables_has_updated_at):
        print(f"  - {t}")

    missing_count = 0
    for sfile in SEEDER_FILES:
        rel_path = os.path.relpath(sfile, PROJECT_ROOT)
        print(f"\nAuditing file: {rel_path}")
        with open(sfile, 'r', encoding='utf-8') as f:
            content = f.read()

        for tbl in tables_has_updated_at:
            col_matches = re.findall(r'INTO\s+' + tbl + r'\s*\(([^)]+)\)', content)
            for cols_str in col_matches:
                if 'updated_at' not in cols_str:
                    missing_count += 1
                    print(f"  [!] Missing 'updated_at' in table '{tbl}' query in {rel_path}")

    if missing_count == 0:
        print("\n[SUCCESS] All Room entity tables with updated_at are fully covered in seeders!")
    else:
        print(f"\n[FAILURE] Found {missing_count} seeder queries missing required columns.")

if __name__ == '__main__':
    audit_schema()
