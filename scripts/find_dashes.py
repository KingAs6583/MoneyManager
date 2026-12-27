import os

def find_dashes(root_dir):
    # Em dash (U+2014) and En dash (U+2013)
    em_dash = '—'
    en_dash = '–'

    results = []

    for dirpath, dirnames, filenames in os.walk(root_dir):
        dirnames[:] = [d for d in dirnames if not d.startswith('.') and d != 'build']

        for filename in filenames:
            if filename.endswith('.kt') or filename.endswith('.xml'):
                filepath = os.path.join(dirpath, filename)
                try:
                    with open(filepath, 'r', encoding='utf-8') as f:
                        for line_no, line in enumerate(f, 1):
                            if em_dash in line or en_dash in line:
                                found = []
                                if em_dash in line: found.append("EM-DASH")
                                if en_dash in line: found.append("EN-DASH")
                                results.append(f"[{' & '.join(found)}] {filepath}:{line_no} -> {line.strip()}")
                except UnicodeDecodeError:
                    pass

    return results

if __name__ == '__main__':
    script_dir = os.path.dirname(os.path.abspath(__file__))
    project_root = os.path.join(os.path.dirname(script_dir), 'app', 'src', 'main')
    matches = find_dashes(project_root)

    output_file = os.path.join(script_dir, 'dash_results.txt')
    with open(output_file, 'w', encoding='utf-8') as out:
        out.write('\n'.join(matches))

    print(f"Found {len(matches)} occurrences.")
