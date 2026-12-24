"""Atlas ksztaltow UI Nyx: cwiartki kola (wypelnione i obrys 1 px) dla kazdego promienia 1..96 px.

Uklad liczy tak samo Draw.java (static init) - zmieniasz tu, zmien i tam.
Uzycie: python tools/gen_shapes.py <plik.png>
"""
import sys
import numpy as np
from PIL import Image

N, RMAX, SS = 1024, 96, 8
out = np.zeros((N, N), np.float64)


def quarter(r, ring):
    # komorka (r+2)^2: 1 px zapasu z kazdej strony; lewy gorny rog, srodek kola w (r, r)
    n = r + 2
    c = (np.arange(n * SS) + 0.5) / SS - 1
    d = np.hypot(c[None, :] - r, c[:, None] - r)
    # srodek i dalej: przedluzenie prostej krawedzi, zeby filtrowanie nie robilo szwow
    dx, dy = np.minimum(c[None, :] - r, 0), np.minimum(c[:, None] - r, 0)
    d = np.hypot(dx, dy)
    m = (d <= r) & (d > r - 1) if ring else d <= r
    return m.reshape(n, SS, n, SS).mean((1, 3))


x = y = row = 0
for r in range(RMAX, 0, -1):
    for ring in (False, True):
        s = r + 2
        if x + s > N:
            x, y, row = 0, y + row, 0
        row = max(row, s)
        assert y + s <= N - 8, "atlas za maly"
        out[y:y + s, x:x + s] = quarter(r, ring)
        x += s
print("zajete do y =", y + row)
out[N - 8:, N - 8:] = 1
a = np.round(out * 255).astype(np.uint8)
img = np.full((N, N, 4), 255, np.uint8)
img[..., 3] = a
Image.fromarray(img).save(sys.argv[1], optimize=True)
open(sys.argv[1] + ".mcmeta", "w").write('{"texture": {"blur": true}}')
