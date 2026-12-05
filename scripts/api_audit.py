# -*- coding: utf-8 -*-
"""比对前端调用与后端 OpenAPI，列出对不上的接口。"""
import json, re, pathlib, sys

root = pathlib.Path(r'D:\mida-main')
doc = json.load(open(root / '_api-docs.json', encoding='utf-8'))

def norm(p):
    p = re.sub(r'\{[^}]*\}', '{}', p)
    p = re.sub(r'//+', '/', p)
    if len(p) > 1:
        p = p.rstrip('/')
    return p

backend = {}
for path, ops in doc['paths'].items():
    for m in ops:
        if m.lower() in ('get', 'post', 'put', 'delete', 'patch'):
            backend.setdefault(norm(path), set()).add(m.upper())

call_re = re.compile(r"\b(get|post|put|patch|delete)\s*\(\s*[`'\"]([^`'\"]+)[`'\"]", re.I)

def scan(files, prefix, label, rewrite=None):
    rows = []
    for f in files:
        text = f.read_text(encoding='utf-8', errors='ignore')
        for m, raw in call_re.findall(text):
            if raw.startswith('http') or raw.startswith('/admin-api') or raw.startswith('/api/'):
                continue
            path = re.sub(r'\$\{[^}]*\}', '{}', raw)
            path = re.sub(r'/\$\{[^}]*\}', '/{}', path)
            full = prefix + path
            if rewrite:
                full = rewrite(full) or full
            rows.append((label, f.relative_to(root).as_posix(), m.upper(), full, raw))
    return rows

rows = []
rows += scan(sorted((root / 'mida-h5/src/api').glob('*.js')), '/api/v1', 'h5')
rows += scan(sorted((root / 'mida-h5/src/views').glob('*.vue')), '/api/v1', 'h5-view')
rows += scan(sorted((root / 'mida-h5/src/components').glob('*.vue')), '/api/v1', 'h5-comp')

# admin：按导入的实例区分前缀
admin_files = sorted((root / 'mida-admin/src/api').glob('*.js'))
admin_base = {'adminHttp': '/admin-api', 'v1Http': '/api/v1', 'internalHttp': '/api'}
for f in admin_files:
    text = f.read_text(encoding='utf-8', errors='ignore')
    for inst, base in admin_base.items():
        pat = re.compile(inst + r"\s*\.\s*(get|post|put|patch|delete)\s*\(\s*[`'\"]([^`'\"]+)")
        for m, raw in pat.findall(text):
            path = re.sub(r'\$\{[^}]*\}', '{}', raw)
            rows.append(('admin', f.relative_to(root).as_posix(), m.upper(), base + path, raw))

ok, bad = [], []
for label, src, method, full, raw in rows:
    key = norm(full)
    methods = backend.get(key)
    if methods and method in methods:
        ok.append((label, src, method, full))
    else:
        bad.append((label, src, method, full, sorted(methods) if methods else []))

print(f'调用点总数 {len(rows)}，完全匹配 {len(ok)}，对不上 {len(bad)}')
print('\n=== 对不上（可能 404 或方法不符）===')
seen = set()
for label, src, method, full, methods in bad:
    sig = (method, full)
    if sig in seen:
        continue
    seen.add(sig)
    hint = f'后端有同路径但方法={methods}' if methods else '后端无此路径'
    print(f'{method:6} {full:60} {hint:28} <- {src}')
