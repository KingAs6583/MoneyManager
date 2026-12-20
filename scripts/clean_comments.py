import argparse, json, pathlib, re

parser = argparse.ArgumentParser(description='Strip noisy HTML/comments from pr4_comments.json')
parser.add_argument('directory', nargs='?', default='.', help='Directory containing pr4_comments.json')
args = parser.parse_args()

s = pathlib.Path(args.directory)
data = json.loads((s / 'pr4_comments.json').read_text(encoding='utf-8-sig'))
if isinstance(data, dict) and 'value' in data:
    data = data['value']
if isinstance(data, list) and len(data) == 1 and isinstance(data[0], list):
    data = data[0]

def strip_noise(text):
    text = re.sub(r'<!--.*?-->', '', text, flags=re.S)
    text = re.sub(r'<picture>.*?</picture>', '', text, flags=re.S)
    text = re.sub(r'<details>.*?</details>', '', text, flags=re.S)
    text = re.sub(r'<[^>]+>', '', text)
    lines = [l.strip() for l in text.splitlines() if l.strip()]
    return ' | '.join(lines)

out = []
for i, c in enumerate(data, 1):
    line = c.get('line') or c.get('original_line')
    author = c['user']['login']
    body = strip_noise(c.get('body') or '')
    if len(body) > 260:
        body = body[:260] + '...'
    out.append(f"[{i}] ({author}) {c.get('path')}:{line} => {body}")

(s / 'pr4_comments_clean.txt').write_text('\n'.join(out), encoding='utf-8')
print(f"Wrote {len(out)} lines to pr4_comments_clean.txt")
