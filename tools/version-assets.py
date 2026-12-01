#!/usr/bin/env python3
"""Version local static assets by content; safe to run before every static-site deployment."""
from pathlib import Path
from urllib.parse import urlsplit, urlunsplit, parse_qsl, urlencode, unquote
import hashlib,re,sys
root=Path(sys.argv[1] if len(sys.argv)>1 else Path(__file__).resolve().parents[1]).resolve()
extensions={'.css','.js','.png','.jpg','.jpeg','.webp','.avif','.svg','.ico','.woff','.woff2','.ttf','.mp4'}
def version(url,document):
 parts=urlsplit(url)
 if parts.scheme or parts.netloc or not parts.path or Path(parts.path).suffix.lower() not in extensions:return url
 asset=(root/unquote(parts.path).lstrip('/')) if parts.path.startswith('/') else (document.parent/unquote(parts.path))
 asset=asset.resolve()
 try:asset.relative_to(root)
 except ValueError:return url
 if not asset.is_file():raise SystemExit('Missing local asset: '+str(asset))
 digest=hashlib.sha256(asset.read_bytes()).hexdigest()[:12]
 query=[(k,v) for k,v in parse_qsl(parts.query) if k!='v']+[('v',digest)]
 return urlunsplit(('', '',parts.path,urlencode(query),parts.fragment))
changed=[]
for document in sorted(root.rglob('*.css'))+sorted(root.rglob('*.html')):
 if any(part.startswith('.') for part in document.relative_to(root).parts):continue
 text=document.read_text()
 if document.suffix=='.css':
  updated=re.sub(r'url\(([^)]*)\)',lambda m:'url("'+version(m.group(1).strip().strip('\"\''),document)+'")',text)
 else:
  updated=re.sub(r'\b(src|href|poster|content)="([^"]+)"',lambda m:m.group(1)+'="'+version(m.group(2),document)+'"',text)
 if updated!=text:document.write_text(updated);changed.append(str(document.relative_to(root)))
print('Versioned assets in',root,':',len(changed),'files updated')
