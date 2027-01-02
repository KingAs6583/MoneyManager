import os
from pathlib import Path
import re

def find_info_icons(root_dir):
    results = []

    for dirpath, dirnames, filenames in os.walk(root_dir):
        # Skip build directories
        dirnames[:] = [d for d in dirnames if not d.startswith('.') and d != 'build']

        for filename in filenames:
            if filename.endswith('.kt') or filename.endswith('.xml'):
                filepath = os.path.join(dirpath, filename)
                try:
                    with open(filepath, 'r', encoding='utf-8') as f:
                        lines = f.readlines()

                        # Find occurrences of InfoIconButton or similar
                        for i, line in enumerate(lines):
                            if 'InfoIconButton' in line:
                                # Try to extract the HelpTopic to provide better context
                                topic = "Unknown Topic"

                                # Look ahead a few lines to find the topic parameter
                                for j in range(i, min(i + 5, len(lines))):
                                    topic_match = re.search(r'topic\s*=\s*HelpTopic\.([A-Z_]+)', lines[j])
                                    if topic_match:
                                        topic = topic_match.group(1)
                                        break

                                # Get the relative path for cleaner output
                                rel_path = os.path.relpath(filepath, root_dir)
                                results.append(f"{rel_path}:{i+1} -> Topic: {topic}")

                except UnicodeDecodeError:
                    pass
                except Exception as e:
                    print(f"Error reading {filepath}: {e}")

    return results

if __name__ == '__main__':
    script_dir = Path(__file__).resolve().parent
    project_root = script_dir.parent / 'app' / 'src' / 'main'
    print("Scanning for InfoIconButton usages...")

    matches = find_info_icons(str(project_root))

    output_file = script_dir / 'info_icon_results.txt'
    with open(output_file, 'w', encoding='utf-8') as out:
        if matches:
            out.write(f"Found {len(matches)} InfoIconButtons:\n")
            out.write("-" * 50 + "\n")
            out.write('\n'.join(matches))
        else:
            out.write("No InfoIconButton usages found.")

    print(f"Done. Found {len(matches)} occurrences. Results saved to {output_file}")
