"""Generator nieb Nyx: panoramy equirectangular (u = długość, v = 0 zenit .. 1 nadir).

python tools/gen_skies.py <katalog_tekstur_nieba> <katalog_miniatur> [id ...]
"""
import os
import sys

import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter

W, H = 2048, 1024
CHUNK = 256
N = 128
_LAT = {}


def lattice(seed):
    if seed not in _LAT:
        _LAT[seed] = np.random.default_rng(seed).random((N, N, N), dtype=np.float32)
    return _LAT[seed]


def vnoise(x, y, z, seed):
    g = lattice(seed)
    xf, yf, zf = np.floor(x), np.floor(y), np.floor(z)
    fx, fy, fz = x - xf, y - yf, z - zf
    fx = fx * fx * (3 - 2 * fx)
    fy = fy * fy * (3 - 2 * fy)
    fz = fz * fz * (3 - 2 * fz)
    xi, yi, zi = xf.astype(np.int64) % N, yf.astype(np.int64) % N, zf.astype(np.int64) % N
    x1, y1, z1 = (xi + 1) % N, (yi + 1) % N, (zi + 1) % N
    c00 = g[xi, yi, zi] + (g[x1, yi, zi] - g[xi, yi, zi]) * fx
    c10 = g[xi, y1, zi] + (g[x1, y1, zi] - g[xi, y1, zi]) * fx
    c01 = g[xi, yi, z1] + (g[x1, yi, z1] - g[xi, yi, z1]) * fx
    c11 = g[xi, y1, z1] + (g[x1, y1, z1] - g[xi, y1, z1]) * fx
    c0 = c00 + (c10 - c00) * fy
    c1 = c01 + (c11 - c01) * fy
    return c0 + (c1 - c0) * fz


def fbm(x, y, z, seed, octaves=6, lac=2.03, gain=0.5):
    s = np.zeros_like(x)
    a, norm = 0.5, 0.0
    for o in range(octaves):
        s += a * vnoise(x, y, z, seed)
        norm += a
        x, y, z = x * lac + 17.31, y * lac + 3.17, z * lac + 9.73
        a *= gain
    # ~[0,1] z większym kontrastem
    return np.clip((s / norm - 0.5) * 1.9 + 0.5, 0, 1)


def ss(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def mix(a, b, t):
    t = np.asarray(t, np.float32)
    if t.ndim and t.shape[-1] not in (1, 3):
        t = t[..., None]
    return a + (np.asarray(b, np.float32) - a) * t


def col(c):
    return np.asarray(c, np.float32)


def grad(e, stops):
    """Kolor wg wysokości nad horyzontem (stopnie)."""
    xs = [s[0] for s in stops]
    out = np.empty(e.shape + (3,), np.float32)
    for k in range(3):
        out[..., k] = np.interp(e, xs, [s[1][k] for s in stops])
    return out


def dirs(r0, r1):
    v = (np.arange(r0, r1, dtype=np.float32) + 0.5) / H
    u = (np.arange(W, dtype=np.float32) + 0.5) / W
    lat = (np.pi / 2 - np.pi * v)[:, None]
    lon = (2 * np.pi * u)[None, :]
    cl = np.cos(lat)
    dx = (cl * np.cos(lon)).astype(np.float32)
    dy = np.broadcast_to(np.sin(lat), dx.shape).astype(np.float32)
    dz = (cl * np.sin(lon)).astype(np.float32)
    return dx, dy, dz


# ── gwiazdy: rozmieszczone jako lista i rozmazane z prawidłowym kształtem na panoramie ──

def star_layer(n, seed, weight=None, sigma_px=0.75, bright=6.0, halo=0.0, tint=0.25, min_e=-4.0):
    rng = np.random.default_rng(seed)
    out = np.zeros((H, W, 3), np.float32)
    pts = []
    while len(pts) < n:
        v = rng.normal(size=(n * 2, 3))
        v /= np.linalg.norm(v, axis=1, keepdims=True)
        v = v[np.degrees(np.arcsin(v[:, 1])) > min_e]
        if weight is not None:
            v = v[rng.random(len(v)) < weight(v)]
        pts.extend(v.tolist())
    pts = np.array(pts[:n], np.float32)
    mag = rng.random(n) ** bright
    temp = rng.random(n)
    px_ang = np.pi / H
    for (x, y, z), m, t in zip(pts, mag, temp):
        c = np.array([1.0 - tint * max(0, 0.5 - t) * 2, 1.0 - tint * 0.3 * abs(t - 0.5), 1.0 - tint * max(0, t - 0.5) * 2], np.float32)
        sig = sigma_px * px_ang * (1 + 0.9 * m)
        rad = sig * (3 + (8 if halo and m > 0.35 else 0))
        lat, lon = np.arcsin(y), np.arctan2(z, x) % (2 * np.pi)
        r0 = int(max(0, (np.pi / 2 - lat - rad) / np.pi * H - 1))
        r1 = int(min(H, (np.pi / 2 - lat + rad) / np.pi * H + 2))
        cosl = max(np.cos(lat), 0.02)
        half = min(W // 2, int(rad / cosl / (2 * np.pi) * W) + 2)
        c0 = int(lon / (2 * np.pi) * W)
        cols = np.arange(c0 - half, c0 + half + 1) % W
        vv = (np.arange(r0, r1) + 0.5) / H
        uu = (cols + 0.5) / W
        la = (np.pi / 2 - np.pi * vv)[:, None]
        lo = (2 * np.pi * uu)[None, :]
        cl = np.cos(la)
        dot = cl * np.cos(lo) * x + np.sin(la) * y + cl * np.sin(lo) * z
        ang = np.arccos(np.clip(dot, -1, 1))
        val = np.exp(-0.5 * (ang / sig) ** 2) * (0.25 + 1.6 * m)
        if halo and m > 0.35:
            val += np.exp(-ang / (sig * 4)) * halo * m
        out[r0:r1][:, cols] += val[..., None].astype(np.float32) * c
    return out


def render(fn, star=None, star_vis=None):
    img = np.zeros((H, W, 3), np.float32)
    vis = np.ones((H, W), np.float32)
    for r0 in range(0, H, CHUNK):
        r1 = min(H, r0 + CHUNK)
        dx, dy, dz = dirs(r0, r1)
        res = fn(dx, dy, dz)
        if isinstance(res, tuple):
            img[r0:r1], vis[r0:r1] = res
        else:
            img[r0:r1] = res
    if star is not None:
        img += star * vis[..., None]
    return img


def clouds(dx, dy, dz, seed, scale=1.6, cover=0.5, soft=0.16, stretch=(1, 1), warp=0.12, fade=0.16, oct=6):
    """Chmury na płaszczyźnie nad graczem (prawdziwa perspektywa)."""
    y = np.maximum(dy, 0.012)
    t = 1.0 / y
    px, pz = dx * t * scale * stretch[0], dz * t * scale * stretch[1]
    w1 = fbm(px * 0.5, pz * 0.5, np.full_like(px, 1.7), seed + 100, 4)
    px2, pz2 = px + (w1 - 0.5) * warp * 4, pz + (w1 - 0.5) * warp * 4
    d = fbm(px2, pz2, np.full_like(px, 4.3), seed, oct)
    d_l = fbm(px2 + 0.08, pz2 + 0.08, np.full_like(px, 4.3), seed, oct)
    dens = ss(cover, cover + soft, d)
    light = np.clip(0.55 + (d - d_l) * 7.0, 0, 1)
    thick = ss(cover, cover + soft * 3.5, d)
    f = ss(0.0, fade, dy)
    return dens * f, light, thick


def dither(img, seed=3):
    rng = np.random.default_rng(seed)
    n = (rng.random(img.shape, np.float32) - 0.5) * (0.7 / 255.0)
    return np.clip(img + n, 0, 1)


def save(img, sky_dir, thumb_dir, sid):
    a = (dither(np.clip(img, 0, 1)) * 255 + 0.5).astype(np.uint8)
    im = Image.fromarray(a, "RGB")
    im.save(os.path.join(sky_dir, sid + ".png"), optimize=True)
    with open(os.path.join(sky_dir, sid + ".png.mcmeta"), "w") as f:
        f.write('{"texture": {"blur": true}}')
    th = im.crop((0, int(H * 0.27), W // 2, int(H * 0.5))).resize((640, 120), Image.LANCZOS).resize((320, 60), Image.LANCZOS)
    th.save(os.path.join(thumb_dir, "sky_" + sid + "_thumb.png"), optimize=True)


def elev(dy):
    return np.degrees(np.arcsin(np.clip(dy, -1, 1)))


# ── noce ──

def milkyway():
    n = np.array([0.35, 0.52, 0.78], np.float32)
    n /= np.linalg.norm(n)
    core = np.array([0.80, 0.42, -0.43], np.float32)
    core -= n * core.dot(n)
    core /= np.linalg.norm(core)

    def band(v):
        return np.exp(-((v @ n) / 0.2) ** 2)

    s1 = star_layer(10000, 11, sigma_px=0.6, bright=9, halo=0.25)
    s2 = star_layer(26000, 12, weight=lambda v: band(v) ** 1.5, sigma_px=0.55, bright=12, tint=0.4) * 0.6

    def fn(dx, dy, dz):
        e = elev(dy)
        base = grad(e, [(-90, (0.01, 0.012, 0.03)), (0, (0.07, 0.085, 0.16)), (12, (0.03, 0.045, 0.1)), (90, (0.006, 0.01, 0.03))])
        b = dx * n[0] + dy * n[1] + dz * n[2]
        bd = np.exp(-(b / 0.2) ** 2)
        cdot = dx * core[0] + dy * core[1] + dz * core[2]
        cg = np.exp(-(1 - cdot) / 0.35)
        f = fbm(dx * 3, dy * 3, dz * 3, 21)
        f2 = fbm(dx * 9 + 2, dy * 9, dz * 9, 22)
        dust = ss(0.48, 0.66, fbm(dx * 5 + 7, dy * 5, dz * 5, 23)) * ss(0.3, 0.9, bd)
        glow = bd * (0.25 + 0.75 * f) * (0.5 + 0.9 * cg) * (0.7 + 0.5 * f2)
        c = mix(col((0.55, 0.62, 0.85)), col((1.0, 0.82, 0.62)), cg)
        img = base + c * (glow * (1 - 0.85 * dust))[..., None] * 0.42
        img += col((0.10, 0.07, 0.09)) * np.exp(-np.maximum(e, 0) / 6)[..., None] * 0.6
        return img, np.clip(1 - dust * 0.8, 0, 1) * ss(-3, 6, e)

    return render(fn, s1 + s2)


def aurora(palette, seed):
    lon = (np.arange(W) + 0.5) / W * 2 * np.pi
    cx, cz = np.cos(lon).astype(np.float32), np.sin(lon).astype(np.float32)
    one = np.ones_like(cx)

    def n1(f, s, oct=5):
        return fbm(cx * f, cz * f, one * (s * 1.37), seed + s, oct)

    v = (np.arange(H) + 0.5) / H
    e = np.degrees(np.pi / 2 - np.pi * v)[:, None]
    layer = np.zeros((H, W, 3), np.float32)
    for k, (c_lo, c_hi, c_edge) in enumerate(palette):
        center = 16 + 12 * k + 22 * (n1(1.3, 10 + k) - 0.5)
        presence = gaussian_filter(ss(0.22, 0.72, n1(2.2, 20 + k)), 40, mode="wrap")
        streak = 0.45 + 0.55 * ss(0.2, 0.85, n1(60, 30 + k, 3)) * (0.6 + 0.4 * n1(14, 40 + k, 3))
        center = gaussian_filter(center, 25, mode="wrap")
        height = 10 + 14 * n1(3, 50 + k)
        h = e - center[None, :]
        lower = np.exp(-(np.minimum(h, 0) / 1.6) ** 2)
        upper = np.exp(-np.maximum(h, 0) / height[None, :])
        inten = lower * upper * (presence * streak)[None, :]
        t = np.clip(h / (height[None, :] * 1.4), 0, 1)
        c = mix(col(c_lo), col(c_hi), t)
        c += col(c_edge) * (np.exp(-(h / 1.2) ** 2) * 0.5)[..., None]
        layer += c * inten[..., None] * (1.0 - 0.25 * k)
    bloom = gaussian_filter(layer, sigma=(14, 14, 0), mode=("nearest", "wrap", "nearest"))
    return layer * 0.9 + bloom * 0.8


def borealis(palette=None, seed=31, tone=((0.005, 0.02, 0.03), (0.03, 0.08, 0.1), (0.01, 0.035, 0.06), (0.004, 0.01, 0.025))):
    pal = palette or [((0.2, 1.0, 0.55), (0.45, 0.25, 0.95), (1.0, 0.35, 0.55)),
                      ((0.15, 0.9, 0.65), (0.25, 0.45, 1.0), (0.9, 0.3, 0.6)),
                      ((0.3, 1.0, 0.4), (0.6, 0.3, 0.9), (1.0, 0.4, 0.4))]
    au = aurora(pal, seed)
    s = star_layer(9000, seed, sigma_px=0.6, bright=9, halo=0.2)

    def fn(dx, dy, dz):
        e = elev(dy)
        base = grad(e, [(-90, tone[0]), (0, tone[1]), (15, tone[2]), (90, tone[3])])
        return base, ss(-3, 8, e)

    img = render(fn, s)
    lum = au.max(axis=2, keepdims=True)
    return img * (1 - np.clip(lum, 0, 0.7)) + au


def pink_aurora():
    pal = [((1.0, 0.35, 0.75), (0.45, 0.3, 1.0), (1.0, 0.8, 0.9)),
           ((0.75, 0.35, 1.0), (0.2, 0.55, 1.0), (1.0, 0.5, 0.8)),
           ((1.0, 0.45, 0.6), (0.6, 0.35, 1.0), (1.0, 0.7, 0.8))]
    return borealis(pal, 47, ((0.02, 0.005, 0.03), (0.09, 0.03, 0.12), (0.04, 0.015, 0.08), (0.01, 0.006, 0.03)))


def cosmic():
    s = star_layer(12000, 61, sigma_px=0.6, bright=9, halo=0.45, tint=0.5)

    def fn(dx, dy, dz):
        e = elev(dy)
        base = grad(e, [(-90, (0.01, 0.005, 0.02)), (0, (0.06, 0.03, 0.09)), (20, (0.02, 0.01, 0.045)), (90, (0.008, 0.005, 0.02))])
        w = fbm(dx * 1.5, dy * 1.5, dz * 1.5, 70, 4)
        qx, qy, qz = dx + (w - 0.5) * 0.8, dy + (w - 0.5) * 0.8, dz + (w - 0.5) * 0.8
        f1 = fbm(qx * 2.2, qy * 2.2, qz * 2.2, 71)
        f2 = fbm(qx * 3.5 + 4, qy * 3.5, qz * 3.5, 72)
        f3 = fbm(qx * 7, qy * 7, qz * 7, 73)
        neb = ss(0.38, 0.85, f1) ** 1.4 * (0.6 + 0.6 * f3)
        c = mix(mix(col((0.2, 0.4, 1.0)), col((0.7, 0.3, 1.0)), ss(0.3, 0.6, f2)), col((1.0, 0.35, 0.65)), ss(0.55, 0.8, f2))
        core = ss(0.7, 0.95, f1) * 0.6
        dust = ss(0.55, 0.75, fbm(qx * 4 + 9, qy * 4, qz * 4, 74))
        img = base + c * (neb * (1 - 0.7 * dust))[..., None] * 0.55 + col((1.0, 0.9, 0.95)) * (core * neb)[..., None] * 0.35
        return img, ss(-3, 6, e) * (1 - dust * 0.6)

    return render(fn, s)


def twilight():
    s = star_layer(7000, 81, sigma_px=0.6, bright=9, halo=0.2)

    def fn(dx, dy, dz):
        e = elev(dy)
        warm = np.maximum(dx, 0) ** 2
        cool = grad(e, [(-90, (0.03, 0.03, 0.08)), (0, (0.55, 0.35, 0.55)), (6, (0.42, 0.25, 0.5)), (18, (0.18, 0.13, 0.38)),
                        (40, (0.06, 0.06, 0.2)), (90, (0.02, 0.025, 0.09))])
        hot = grad(e, [(-90, (0.05, 0.03, 0.06)), (0, (1.0, 0.55, 0.3)), (5, (0.95, 0.42, 0.38)), (14, (0.6, 0.28, 0.5)),
                       (35, (0.12, 0.08, 0.28)), (90, (0.02, 0.025, 0.09))])
        img = mix(cool, hot, warm)
        dens, light, thick = clouds(dx, dy, dz, 83, scale=0.9, cover=0.56, soft=0.14, stretch=(0.35, 1.6), fade=0.08)
        cc = mix(col((0.16, 0.08, 0.2)), mix(col((0.95, 0.45, 0.45)), col((1.0, 0.75, 0.5)), warm), (light * (0.4 + 0.6 * warm))[..., None] * 0.8)
        img = mix(img, cc, dens * 0.85)
        return img, ss(12, 35, e) * (1 - dens)

    return render(fn, s)


def bloodmoon():
    s = star_layer(5000, 91, sigma_px=0.7, bright=8, tint=0.0)

    def fn(dx, dy, dz):
        e = elev(dy)
        img = grad(e, [(-90, (0.03, 0.0, 0.005)), (0, (0.42, 0.05, 0.05)), (10, (0.24, 0.02, 0.035)), (40, (0.09, 0.008, 0.02)),
                       (90, (0.03, 0.004, 0.012))])
        dens, light, thick = clouds(dx, dy, dz, 93, scale=1.3, cover=0.5, soft=0.2)
        cc = mix(col((0.08, 0.005, 0.01)), col((0.75, 0.12, 0.08)), (light ** 1.5)[..., None])
        img = mix(img, cc, dens * 0.9)
        return img, ss(5, 30, e) * (1 - dens) * 0.6

    return render(fn, s * col((1.0, 0.75, 0.7)))


# ── dni ──

def day(zen, mid, hor, cloud_hi, cloud_lo, seed, cover=0.5, soft=0.16, scale=1.6, stretch=(1, 1), alpha=1.0, below=(0.55, 0.62, 0.7), warm=None):
    def fn(dx, dy, dz):
        e = elev(dy)
        img = grad(e, [(-90, below), (0, hor), (12, mid), (90, zen)])
        if warm is not None:
            w = (np.maximum(dx, 0) ** 3)[..., None] * np.exp(-np.maximum(e, 0) / 18)[..., None]
            img = mix(img, col(warm), w * 0.75)
        dens, light, thick = clouds(dx, dy, dz, seed, scale=scale, cover=cover, soft=soft, stretch=stretch)
        cc = mix(col(cloud_lo), col(cloud_hi), (light * (1 - 0.35 * thick) + 0.25 * (1 - thick))[..., None].clip(0, 1))
        if warm is not None:
            cc = mix(cc, col(warm) * 1.05, (np.maximum(dx, 0) ** 2 * light * 0.6)[..., None])
        hz = np.exp(-np.maximum(e, 0) / 4)[..., None]
        cc = mix(cc, img, hz * 0.6)
        return mix(img, cc, dens * alpha)

    return render(fn)


SKIES = {
    "milkyway": milkyway,
    "borealis": borealis,
    "pink_aurora": pink_aurora,
    "cosmic": cosmic,
    "twilight": twilight,
    "bloodmoon": bloodmoon,
    "cumulus": lambda: day((0.13, 0.36, 0.82), (0.38, 0.6, 0.92), (0.74, 0.85, 0.96), (1.0, 1.0, 1.0), (0.6, 0.67, 0.78), 101,
                           cover=0.52, soft=0.13),
    "cotton_candy": lambda: day((0.45, 0.55, 0.95), (0.8, 0.66, 0.92), (1.0, 0.8, 0.85), (1.0, 0.9, 0.95), (0.74, 0.6, 0.86), 111,
                                cover=0.5, soft=0.2, below=(0.7, 0.6, 0.75)),
    "sunrise": lambda: day((0.2, 0.38, 0.72), (0.7, 0.62, 0.7), (1.0, 0.7, 0.48), (1.0, 0.88, 0.72), (0.5, 0.42, 0.55), 121,
                           cover=0.54, soft=0.15, warm=(1.0, 0.55, 0.25), below=(0.5, 0.4, 0.4)),
    "cirrus": lambda: day((0.06, 0.24, 0.66), (0.28, 0.5, 0.86), (0.62, 0.79, 0.95), (1.0, 1.0, 1.0), (0.78, 0.85, 0.95), 131,
                          cover=0.5, soft=0.22, scale=0.8, stretch=(0.25, 2.4), alpha=0.7),
    "lavender": lambda: day((0.42, 0.4, 0.85), (0.66, 0.6, 0.92), (0.9, 0.84, 0.97), (1.0, 0.97, 1.0), (0.7, 0.64, 0.86), 141,
                            cover=0.55, soft=0.22, scale=1.2, stretch=(0.6, 1.3), alpha=0.85, below=(0.6, 0.56, 0.72)),
    "tropical": lambda: day((0.0, 0.45, 0.85), (0.25, 0.72, 0.95), (0.62, 0.92, 0.98), (1.0, 1.0, 1.0), (0.66, 0.78, 0.86), 151,
                            cover=0.6, soft=0.1, scale=2.2, below=(0.45, 0.7, 0.75)),
}

if __name__ == "__main__":
    sky_dir, thumb_dir = sys.argv[1], sys.argv[2]
    ids = sys.argv[3:] or list(SKIES)
    for sid in ids:
        img = SKIES[sid]()
        save(img, sky_dir, thumb_dir, sid)
        print(sid, os.path.getsize(os.path.join(sky_dir, sid + ".png")) // 1024, "KB", flush=True)
