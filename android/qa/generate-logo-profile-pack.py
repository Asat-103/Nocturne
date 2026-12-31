#!/usr/bin/env python3
"""Pack the original generated Java glyph/alpha tables without modifying artwork.
Usage: python generate-logo-profile-pack.py OLD_SOURCE_DIR OUTPUT_KOTLIN.
The authoritative original source is the Alpha05 checkpoint; no font rasterization
or image extraction occurs during this deterministic byte-preserving repack.
"""
import base64, gzip, json, re, struct, sys
from pathlib import Path

source=Path(sys.argv[1]); output=Path(sys.argv[2])
def strings(file):
    return [base64.b64decode(s,validate=True) for s in re.findall(r'"([A-Za-z0-9+/=]+)"',(source/file).read_text())]
def ints(file,name):
    t=(source/file).read_text()
    s=re.search(r'\b'+name+r'\s*=\s*(\{.*?\});',t,re.S).group(1)
    return json.loads(s.replace('{','[').replace('}',']'))
def bytes_pack(rows):
    return struct.pack('>I',len(rows))+b''.join(struct.pack('>I',len(b))+b for b in rows)
def int_pack(rows):
    return struct.pack('>I',len(rows))+b''.join(struct.pack('>I',len(row))+struct.pack('>'+('i'*len(row)),*row) for row in rows)
data={
 'HORIZONTAL':bytes_pack(strings('SkullHorizontalGlyphs.java')),
 'MASKS':bytes_pack(strings('SkullArtProfiles.java')),
 'VERTICAL':int_pack(ints('SkullGlyphProfiles.java','DATA')),
 'TRIM':int_pack(ints('SkullLayoutData.java','TRIM')),
 'PROTECTED':int_pack(ints('SkullLayoutData.java','PROTECTED')),
 'DECOR':int_pack(ints('SkullLayoutData.java','DECOR')),
 'GLYPHS':int_pack(ints('SkullLayoutData.java','GLYPHS')),
}
lines=['package com.pocketgrimoire.v2.nativeapp','', '// Generated data only: exact original glyph and art profile bytes, gzip-packed.','// Exclude this file from the handwritten implementation byte metric.','internal object LogoProfilePayload {']
for name,raw in data.items():
    packed=base64.b64encode(gzip.compress(raw,compresslevel=9,mtime=0)).decode()
    lines.append(f'    const val {name}_SIZE = {len(raw)}')
    # One const per payload, each below JVM's constant pool UTF maximum; line breaks just aid source control.
    lines.append(f'    const val {name} =')
    for i in range(0,len(packed),120):
        lines.append('        "'+packed[i:i+120]+'"' + (' +' if i+120<len(packed) else ''))
lines.append('}')
output.write_text('\n'.join(lines)+'\n')
