import os
import re

def find_brands(root_dir):
    # Comprehensive list of financial brands to search for
    brands = [
        "Chase", "HDFC", "Kotak", "ICICI", "SBI", "Axis", "Zerodha",
        "Groww", "Upstox", "Angel", "Vanguard", "Fidelity", "Citibank",
        "Amazon", "Starbucks", "Binance", "Kite", "Bajaj"
    ]

    # Create a regex pattern: \b(Chase|HDFC|...)\b case-insensitive
    pattern = re.compile(r'\b(' + '|'.join(brands) + r')\b', re.IGNORECASE)

    results = []

    for dirpath, dirnames, filenames in os.walk(root_dir):
        dirnames[:] = [d for d in dirnames if not d.startswith('.') and d != 'build']

        for filename in filenames:
            if filename.endswith('.kt') or filename.endswith('.xml'):
                filepath = os.path.join(dirpath, filename)
                try:
                    with open(filepath, 'r', encoding='utf-8') as f:
                        for line_no, line in enumerate(f, 1):
                            matches = pattern.findall(line)
                            if matches:
                                # Deduplicate matches on the same line
                                unique_matches = list(set([m.upper() for m in matches]))
                                results.append(f"[{', '.join(unique_matches)}] {filepath}:{line_no} -> {line.strip()}")
                except UnicodeDecodeError:
                    pass

    return results

if __name__ == '__main__':
    project_root = r'D:\Projects\MoneyManager\app\src\main'
    matches = find_brands(project_root)

    output_file = r'D:\Projects\MoneyManager\script\brand_results.txt'
    with open(output_file, 'w', encoding='utf-8') as out:
        out.write('\n'.join(matches))

    print(f"Found {len(matches)} occurrences.")
