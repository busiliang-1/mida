# -*- coding: utf-8 -*-
import json, re, pathlib

root = pathlib.Path(r'D:\mida-main')
doc = json.load(open(root / '_api-docs.json', encoding='utf-8'))

def norm(p):
    p = re.sub(r'\{[^}]*\}', '{}', p)
    p = re.sub(r'//+', '/', p)
    return p.rstrip('/') if len(p) > 1 else p

backend = {norm(k): {m.upper() for m in v if m.lower() in ('get', 'post', 'put', 'delete', 'patch')}
           for k, v in doc['paths'].items()}
call = re.compile(r"\b(get|post|put|patch|delete)\s*\(\s*[`'\"]([^`'\"]+)[`'\"]", re.I)

gets = {}
for f in list((root / 'mida-h5/src/api').glob('*.js')) + list((root / 'mida-h5/src/views').glob('*.vue')):
    for m, raw in call.findall(f.read_text(encoding='utf-8', errors='ignore')):
        if raw.startswith('http') or raw.startswith('/api/'):
            continue
        path = '/api/v1' + re.sub(r'\$\{[^}]*\}', '{}', raw)
        if m.lower() == 'get' and norm(path) in backend and 'GET' in backend[norm(path)]:
            gets.setdefault(norm(path), set()).add(f.name)

for p in sorted(gets):
    print(p, ' <-', ','.join(sorted(gets[p])))
print('TOTAL', len(gets))
