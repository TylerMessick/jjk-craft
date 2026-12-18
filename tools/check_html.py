#!/usr/bin/env python3
"""Static check of a built HTML page (codex, preview pages): no broken refs.
  python3 -I tools/check_html.py <page.html> [...]
Checks: tags balance; every local src/href file exists; data: URIs decode (PNG/JPEG headers); #anchors point at an id;
external hosts only fonts.googleapis.com, fonts.gstatic.com and the three.js CDNs."""
import base64, os, re, sys, urllib.parse
from html.parser import HTMLParser

ALLOWED = {'fonts.googleapis.com', 'fonts.gstatic.com', 'cdn.jsdelivr.net', 'unpkg.com', 'cdnjs.cloudflare.com', 'esm.sh'}
VOID = {'area', 'base', 'br', 'col', 'embed', 'hr', 'img', 'input', 'link', 'meta', 'source', 'track', 'wbr'}


class P(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.stack, self.ids, self.refs, self.errs, self.imgs = [], set(), [], [], 0

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if a.get('id'): self.ids.add(a['id'])
        for k in ('src', 'href'):
            if a.get(k): self.refs.append((tag, a[k]))
        if tag == 'img':
            self.imgs += 1
        if tag not in VOID: self.stack.append((tag, self.getpos()))

    def handle_startendtag(self, tag, attrs):
        self.handle_starttag(tag, attrs)
        if tag not in VOID: self.stack.pop()

    def handle_endtag(self, tag):
        if tag in VOID: return
        if not self.stack:
            self.errs.append('stray </%s> at %s' % (tag, self.getpos()))
            return
        # tolerate optional end tags (p, li, td, tr, th, thead, tbody, option)
        while self.stack and self.stack[-1][0] != tag and self.stack[-1][0] in ('p', 'li', 'td', 'tr', 'th', 'thead', 'tbody', 'option'):
            self.stack.pop()
        if self.stack and self.stack[-1][0] == tag:
            self.stack.pop()
        else:
            self.errs.append('</%s> at %s closes <%s> from %s' % (tag, self.getpos(), *(self.stack[-1] if self.stack else ('?', '?'))))


def check(path):
    src = open(path, encoding='utf-8').read()
    # script bodies can hold markup-like strings; take them out before parsing tags
    body = re.sub(r'(<script\b[^>]*>)[\s\S]*?(</script>)', r'\1\2', src)
    p = P()
    p.feed(body)
    errs = list(p.errs)
    left = [t for t in p.stack if t[0] not in ('p', 'li', 'td', 'tr', 'th', 'thead', 'tbody', 'option', 'html', 'body', 'head')]
    if left: errs.append('unclosed: ' + ', '.join('<%s> %s' % t for t in left[:5]))
    base = os.path.dirname(os.path.abspath(path))
    for tag, ref in p.refs:
        if ref.startswith('#'):
            if ref[1:] and ref[1:] not in p.ids: errs.append('anchor without target: ' + ref)
        elif ref.startswith('data:'):
            m = re.match(r'data:([\w/+.-]+);base64,(.*)$', ref, re.S)
            if not m:
                errs.append('bad data uri: ' + ref[:40]); continue
            raw = base64.b64decode(m.group(2), validate=True)
            if m.group(1) == 'image/png' and not raw.startswith(b'\x89PNG'): errs.append('data uri not PNG')
            if m.group(1) == 'image/jpeg' and not raw.startswith(b'\xff\xd8'): errs.append('data uri not JPEG')
        elif re.match(r'https?://', ref):
            host = urllib.parse.urlparse(ref).hostname
            if host not in ALLOWED: errs.append('external fetch to %s' % host)
        elif ref.startswith(('mailto:', 'javascript:')):
            errs.append('unexpected link: ' + ref[:40])
        else:
            f = os.path.normpath(os.path.join(base, urllib.parse.unquote(ref.split('#')[0].split('?')[0])))
            if not os.path.exists(f): errs.append('missing file: ' + ref)
    for m in re.finditer(r'''url\(\s*['"]?([^'")]+)['"]?\s*\)''', body):  # CSS url() in style blocks and attributes
        ref = m.group(1)
        if ref.startswith(('data:', 'https://fonts.')): continue
        if re.match(r'https?://', ref):
            errs.append('external css url: ' + ref[:60])
        elif not os.path.exists(os.path.normpath(os.path.join(base, urllib.parse.unquote(ref)))):
            errs.append('missing file (css url): ' + ref)
    for m in re.finditer(r'''(?:import\s[^'"]*from\s*|import\(\s*)['"](https?://[^'"]+)['"]''', src):
        host = urllib.parse.urlparse(m.group(1)).hostname
        if host not in ALLOWED: errs.append('external import from %s' % host)
    for m in re.finditer(r'''fetch\(\s*['"](https?://[^'"]+)''', src):
        errs.append('fetch to ' + m.group(1)[:60])
    print('%s: %d bytes, %d refs, %d images, %s' % (os.path.relpath(path), len(src), len(p.refs), p.imgs,
                                                 'OK' if not errs else '%d problems' % len(errs)))
    for x in errs[:30]: print('  ' + x)
    return not errs


if __name__ == '__main__':
    ok = all([check(f) for f in sys.argv[1:]])
    sys.exit(0 if ok else 1)
