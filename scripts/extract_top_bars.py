import os
import re

feature_dir = r"app/src/main/java/com/fidluc/moneymanager/feature"
output = []

def extract_content(content):
    results = []

    # Look for TopBarOverflowMenu options
    overflow_items = re.finditer(r'TopBarOverflowMenuItem\s*\([\s\S]*?\)', content)
    for m in overflow_items:
        params = m.group(0)
        text_match = re.search(r'text\s*=\s*"([^"]+)"', params)
        text = text_match.group(1) if text_match else "Unknown"
        results.append(f"  - [3-Dot Menu Item] {text}")

    # Look for IconButton containing an Icon with contentDescription
    icon_btns = re.finditer(r'IconButton[\s\S]*?contentDescription\s*=\s*"([^"]+)"[\s\S]*?\}', content)
    for m in icon_btns:
        desc = m.group(1)
        results.append(f"  - [Action Icon] {desc}")

    # Look for InfoIconButton
    if "InfoIconButton" in content:
        results.append("  - [Action Icon] Info / Help (InfoIconButton)")

    return list(dict.fromkeys(results))

for root, dirs, files in os.walk(feature_dir):
    for file in files:
        if file.endswith("Screen.kt") or file.endswith("Tab.kt"):
            filepath = os.path.join(root, file)
            with open(filepath, 'r', encoding='utf-8') as f:
                content = f.read()
            actions = extract_content(content)
            if actions:
                output.append(f"### {file} ###")
                output.extend(actions)

with open('top_bar_actions.txt', 'w', encoding='utf-8') as f:
    f.write('\n'.join(output))
print("Done. Wrote to top_bar_actions.txt")