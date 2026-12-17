"""Convierte un paquete de iconos SVG al formato compacto de CLauncher.

Salida (por paquete, en assets/packs/<id>/):
  map.txt      líneas "paquete/clase<TAB>icono" (del appfilter.xml)
  <icono>.txt  primera línea "ancho alto"; luego una línea por trazo:
               "<tipo> <grosor> <matriz|-> <datos de path>"
               tipo: S = trazo, F = relleno, E = relleno par-impar, B = trazo y relleno
"""
import math
import os
import re
import sys
import xml.etree.ElementTree as ET

src_dir, appfilter, out_dir = sys.argv[1], sys.argv[2], sys.argv[3]
DEC = 1  # decimales al redondear

NUM = re.compile(r'[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?')
PARAMS = {'m': 2, 'l': 2, 'h': 1, 'v': 1, 'c': 6, 's': 4, 'q': 4, 't': 2, 'a': 7, 'z': 0}


def fmt(v):
    s = f'{round(v, DEC):.{DEC}f}'.rstrip('0').rstrip('.')
    if s in ('-0', ''):
        s = '0'
    return s


def parse_path(d):
    """Devuelve [(cmd, [nums])] respetando las banderas de los arcos."""
    out = []
    i, n = 0, len(d)
    cmd = None
    while i < n:
        c = d[i]
        if c.isalpha():
            cmd = c
            i += 1
            if cmd in 'zZ':
                out.append((cmd, []))
            continue
        if c in ' ,\t\r\n':
            i += 1
            continue
        if cmd is None:
            raise ValueError('path sin comando')
        k = PARAMS[cmd.lower()]
        nums = []
        while len(nums) < k:
            while i < n and d[i] in ' ,\t\r\n':
                i += 1
            if cmd.lower() == 'a' and len(nums) in (3, 4):
                nums.append(float(d[i]))
                i += 1
                continue
            m = NUM.match(d, i)
            if not m:
                raise ValueError('número esperado en ' + d[i:i + 20])
            nums.append(float(m.group()))
            i = m.end()
        out.append((cmd, nums))
        # Tras un M, las parejas siguientes son L.
        if cmd == 'M':
            cmd = 'L'
        elif cmd == 'm':
            cmd = 'l'
    return out


def to_absolute(cmds):
    """Pasa todo a coordenadas absolutas, para que al redondear no se acumule error."""
    out = []
    cx = cy = sx = sy = 0.0
    for cmd, v in cmds:
        rel = cmd.islower()
        c = cmd.upper()
        v = list(v)
        if c == 'Z':
            out.append(('Z', []))
            cx, cy = sx, sy
            continue
        if rel:
            if c == 'H':
                v[0] += cx
            elif c == 'V':
                v[0] += cy
            elif c == 'A':
                v[5] += cx
                v[6] += cy
            else:
                for j in range(0, len(v), 2):
                    v[j] += cx
                    v[j + 1] += cy
        if c == 'H':
            cx = v[0]
        elif c == 'V':
            cy = v[0]
        else:
            cx, cy = v[-2], v[-1]
        if c == 'M':
            sx, sy = cx, cy
        out.append((c, v))
    return out


def ser_path(cmds):
    parts = []
    last = None
    for cmd, nums in cmds:
        s = '' if cmd == last and cmd not in 'mM' else cmd
        parts.append(s + ' '.join(fmt(v) if not (cmd.lower() == 'a' and j in (3, 4)) else str(int(v))
                                   for j, v in enumerate(nums)))
        last = cmd
    return ' '.join(p for p in parts if p)


def ellipse_d(cx, cy, rx, ry):
    return f'M{cx - rx} {cy}A{rx} {ry} 0 1 0 {cx + rx} {cy}A{rx} {ry} 0 1 0 {cx - rx} {cy}Z'


def rect_d(x, y, w, h, rx, ry):
    if rx <= 0 and ry <= 0:
        return f'M{x} {y}H{x + w}V{y + h}H{x}Z'
    rx = rx or ry
    ry = ry or rx
    rx, ry = min(rx, w / 2), min(ry, h / 2)
    return (f'M{x + rx} {y}H{x + w - rx}A{rx} {ry} 0 0 1 {x + w} {y + ry}V{y + h - ry}'
            f'A{rx} {ry} 0 0 1 {x + w - rx} {y + h}H{x + rx}A{rx} {ry} 0 0 1 {x} {y + h - ry}'
            f'V{y + ry}A{rx} {ry} 0 0 1 {x + rx} {y}Z')


def mul(a, b):
    return (a[0] * b[0] + a[2] * b[1], a[1] * b[0] + a[3] * b[1],
            a[0] * b[2] + a[2] * b[3], a[1] * b[2] + a[3] * b[3],
            a[0] * b[4] + a[2] * b[5] + a[4], a[1] * b[4] + a[3] * b[5] + a[5])


ID = (1, 0, 0, 1, 0, 0)


def parse_transform(t):
    m = ID
    for name, args in re.findall(r'(\w+)\s*\(([^)]*)\)', t or ''):
        v = [float(x) for x in NUM.findall(args)]
        if name == 'matrix':
            x = tuple(v[:6])
        elif name == 'translate':
            x = (1, 0, 0, 1, v[0], v[1] if len(v) > 1 else 0)
        elif name == 'scale':
            x = (v[0], 0, 0, v[1] if len(v) > 1 else v[0], 0, 0)
        elif name == 'rotate':
            r = math.radians(v[0])
            x = (math.cos(r), math.sin(r), -math.sin(r), math.cos(r), 0, 0)
            if len(v) == 3:
                x = mul(mul((1, 0, 0, 1, v[1], v[2]), x), (1, 0, 0, 1, -v[1], -v[2]))
        elif name == 'skewX':
            x = (1, 0, math.tan(math.radians(v[0])), 1, 0, 0)
        elif name == 'skewY':
            x = (1, math.tan(math.radians(v[0])), 0, 1, 0, 0)
        else:
            continue
        m = mul(m, x)
    return m


def css_rules(root):
    rules = {}
    for st in root.iter():
        if st.tag.split('}')[-1] == 'style' and st.text:
            for sel, body in re.findall(r'([^{}]+)\{([^}]*)\}', st.text):
                props = dict((k.strip(), v.strip()) for k, v in
                             (p.split(':', 1) for p in body.split(';') if ':' in p))
                for s in sel.split(','):
                    s = s.strip()
                    if s.startswith('.'):
                        rules.setdefault(s[1:], {}).update(props)
    return rules


STYLE_KEYS = ('fill', 'stroke', 'stroke-width', 'fill-rule', 'display', 'visibility', 'opacity')


def num(v, default=0.0):
    m = NUM.search(v or '')
    return float(m.group()) if m else default


def convert(path):
    root = ET.parse(path).getroot()
    rules = css_rules(root)
    vb = root.get('viewBox')
    if vb:
        x, y, w, h = [float(v) for v in NUM.findall(vb)]
    else:
        x = y = 0
        w, h = num(root.get('width'), 48), num(root.get('height'), 48)
    lines = [f'{fmt(w)} {fmt(h)}']
    base = (1, 0, 0, 1, -x, -y)

    def walk(el, style, m):
        tag = el.tag.split('}')[-1]
        if tag in ('defs', 'style', 'title', 'desc', 'metadata', 'clipPath', 'mask', 'namedview'):
            return
        st = dict(style)
        for k in STYLE_KEYS:
            if el.get(k) is not None:
                st[k] = el.get(k)
        for c in (el.get('class') or '').split():
            st.update({k: v for k, v in rules.get(c, {}).items() if k in STYLE_KEYS})
        if el.get('style'):
            for p in el.get('style').split(';'):
                if ':' in p:
                    k, v = p.split(':', 1)
                    if k.strip() in STYLE_KEYS:
                        st[k.strip()] = v.strip()
        if st.get('display') == 'none' or st.get('visibility') == 'hidden':
            return
        m = mul(m, parse_transform(el.get('transform')))
        g = lambda k: num(el.get(k))
        d = None
        if tag == 'path':
            d = el.get('d')
        elif tag == 'line':
            d = f'M{g("x1")} {g("y1")}L{g("x2")} {g("y2")}'
        elif tag == 'circle':
            d = ellipse_d(g('cx'), g('cy'), g('r'), g('r'))
        elif tag == 'ellipse':
            d = ellipse_d(g('cx'), g('cy'), g('rx'), g('ry'))
        elif tag == 'rect':
            d = rect_d(g('x'), g('y'), g('width'), g('height'), g('rx'), g('ry'))
        elif tag in ('polyline', 'polygon'):
            pts = NUM.findall(el.get('points') or '')
            if len(pts) >= 4:
                d = 'M' + ' '.join(pts[:2]) + 'L' + ' '.join(pts[2:]) + ('Z' if tag == 'polygon' else '')
        if d:
            fill = st.get('fill', '#000').lower()
            stroke = st.get('stroke', 'none').lower()
            has_fill = fill not in ('none', 'transparent')
            has_stroke = stroke not in ('none', 'transparent')
            if num(st.get('opacity'), 1) <= 0.01 or not (has_fill or has_stroke):
                return
            kind = 'B' if has_fill and has_stroke else 'S' if has_stroke else (
                'E' if st.get('fill-rule') == 'evenodd' else 'F')
            sw = num(st.get('stroke-width'), 1)
            mat = '-' if m == ID else ','.join(f'{v:.4g}' for v in m)
            lines.append(f'{kind} {fmt(sw)} {mat} {ser_path(to_absolute(parse_path(d)))}')
        for ch in el:
            walk(ch, st, m)

    walk(root, {}, base)
    return '\n'.join(lines) + '\n'


os.makedirs(out_dir, exist_ok=True)
names = set()
bad = 0
for f in sorted(os.listdir(src_dir)):
    if not f.endswith('.svg'):
        continue
    name = f[:-4].lower()
    if not re.fullmatch(r'[a-z0-9_]+', name):
        continue
    try:
        data = convert(os.path.join(src_dir, f))
    except Exception as e:
        bad += 1
        continue
    if data.count('\n') < 2:
        bad += 1
        continue
    open(os.path.join(out_dir, name + '.txt'), 'w', encoding='utf-8', newline='\n').write(data)
    names.add(name)

mapping = {}
for comp, draw in re.findall(r'component="ComponentInfo\{([^}]+)\}"\s+drawable="([^"]+)"', open(appfilter, encoding='utf-8').read()):
    if draw in names and '/' in comp:
        mapping.setdefault(comp, draw)
open(os.path.join(out_dir, 'map.txt'), 'w', encoding='utf-8', newline='\n').write(
    ''.join(f'{c}\t{d}\n' for c, d in sorted(mapping.items())))
print('iconos', len(names), 'fallidos', bad, 'componentes', len(mapping))
