import os

def find_em_dashes(root_dir):
    # The em dash character
    em_dash = '—'
    results = []

    # Walk through the directory tree
    for dirpath, dirnames, filenames in os.walk(root_dir):
        # Skip build and hidden directories to speed up the search
        dirnames[:] = [d for d in dirnames if not d.startswith('.') and d != 'build']

        for filename in filenames:
            # Focus on Kotlin and UI resource files where text usually resides
            if filename.endswith('.kt') or filename.endswith('.xml'):
                filepath = os.path.join(dirpath, filename)
                try:
                    with open(filepath, 'r', encoding='utf-8') as f:
                        for line_no, line in enumerate(f, 1):
                            if em_dash in line:
                                results.append(f"{filepath}:{line_no} -> {line.strip()}")
                except UnicodeDecodeError:
                    # Skip files that aren't valid UTF-8 text
                    pass
                except Exception as e:
                    print(f"Error reading {filepath}: {e}")

    return results

if __name__ == '__main__':
    project_root = r'D:\Projects\MoneyManager\app\src\main'
    print("Scanning for em dashes...")
    matches = find_em_dashes(project_root)

    output_file = r'D:\Projects\MoneyManager\script\em_dash_results.txt'
    with open(output_file, 'w', encoding='utf-8') as out:
        out.write('\n'.join(matches))

    print(f"Done. Found {len(matches)} occurrences.")
