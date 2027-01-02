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
    os.path.join(PROJECT_ROOT, "app", "src", "main", "java", "com", "fidluc", "moneymanager", "data", "database", "SeederSecondaryEntitiesHelper.kt"),
    os.path.join(PROJECT_ROOT, "app", "src", "debug", "java", "com", "fidluc", "moneymanager", "data", "database", "stresstest", "StressDataSeeder.kt")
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

    # Verify SeederSecondaryEntitiesHelper.kt includes linked_asset_id in staged_transactions
    helper_path = SEEDER_FILES[2]
    helper_content = open(helper_path, 'r', encoding='utf-8').read()
    staged_inserts = re.findall(r'INTO\s+staged_transactions\s*\(([^)]+)\)', helper_content)
    for cols_str in staged_inserts:
        if 'linked_asset_id' not in cols_str:
            missing_count += 1
            print("  [!] Missing 'linked_asset_id' in staged_transactions query in SeederSecondaryEntitiesHelper.kt")

    # Verify generate_stress_db.py uses Room's exported 1.json schema
    schema_json = os.path.join(
        PROJECT_ROOT, "app", "schemas",
        "com.fidluc.moneymanager.data.database.MoneyManagerDatabase", "1.json"
    )
    stress_py = os.path.join(PROJECT_ROOT, "scripts", "generate_stress_db.py")
    if not os.path.exists(schema_json):
        missing_count += 1
        print("  [!] Missing Room schema export: 1.json")
    elif os.path.exists(stress_py):
        stress_content = open(stress_py, 'r', encoding='utf-8').read()
        if '1.json' not in stress_content or 'apply_room_schema' not in stress_content:
            missing_count += 1
            print("  [!] scripts/generate_stress_db.py is not synced with Room 1.json")

    if missing_count == 0:
        print("\n[SUCCESS] All Room entity tables with updated_at and stress DB schema are fully covered!")
    else:
        print(f"\n[FAILURE] Found {missing_count} schema/seeder audit issues.")
        raise SystemExit(1)

if __name__ == '__main__':
    audit_schema()
