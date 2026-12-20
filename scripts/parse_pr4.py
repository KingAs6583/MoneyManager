import argparse
import json
import pathlib
import collections

parser = argparse.ArgumentParser(description='Summarize CodeQL annotations and PR #4 comments')
parser.add_argument('directory', nargs='?', default='.', help='Directory containing codeql_annotations.json and pr4_comments.json')
args = parser.parse_args()

s = pathlib.Path(args.directory)

def load_list(name):
    data = json.loads((s / name).read_text(encoding='utf-8-sig'))
    if isinstance(data, dict) and 'value' in data:
        data = data['value']
    if isinstance(data, list) and len(data) == 1 and isinstance(data[0], list):
        data = data[0]
    return data

print('=== CODEQL ANNOTATIONS ===')
codeql = load_list('codeql_annotations.json')
print(f'Count: {len(codeql)}')
for i, a in enumerate(codeql, 1):
    msg = (a.get('message') or '').replace('\n', ' ').replace('\r', ' ')
    print(f"[{i}] {a.get('annotation_level')} | {a.get('path')}:{a.get('start_line')}-{a.get('end_line')} | {a.get('title')}")
    print(f"    {msg}")

print('\n=== PR #4 INLINE COMMENTS ===')
comments = load_list('pr4_comments.json')
print(f'Total: {len(comments)}')
print('Authors:', collections.Counter(c['user']['login'] for c in comments if isinstance(c, dict) and 'user' in c))
top = [c for c in comments if isinstance(c, dict) and not c.get('in_reply_to_id')]
print(f'Top-level: {len(top)}')
for i, c in enumerate(top, 1):
    line = c.get('line') or c.get('original_line')
    body = ' '.join(x.strip() for x in (c.get('body') or '').splitlines() if x.strip())
    if len(body) > 220:
        body = body[:220] + '...'
    print(f"[{i}] ({c['user']['login']}) {c.get('path')}:{line} :: {body}")
