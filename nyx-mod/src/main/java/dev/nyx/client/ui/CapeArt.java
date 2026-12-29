package dev.nyx.client.ui;

/**
 * Druga kolekcja peleryn Nyx. Wzory są liczone w punkcie: u 0–10 (szerokość), v 0–16 (wysokość, 0 u góry), t = czas (s).
 * Bez obiektów i tablic tworzonych na piksel – klatki animacji liczą się w tle i mają być tanie.
 */
final class CapeArt {
    /** Kategorie w galerii: */
    static final int SPACE = 1, NATURE = 2, BEASTS = 3, EMBLEMS = 4, MAGIC = 5, TECH = 6, PATTERNS = 7;

    /** id, kategoria, animacja (0 = nie, 4 = miękka, 8 = pełna rozdzielczość). Kolejność jest zapisana w ustawieniach – nowe tylko na końcu. */
    record Info(String id, int cat, int anim) {
    }

    static final Info[] ALL = {
            new Info("nebula", SPACE, 4), new Info("saturn", SPACE, 8), new Info("eclipse", SPACE, 4), new Info("moonphase", SPACE, 0),
            new Info("meteor", SPACE, 8), new Info("constellation", SPACE, 8), new Info("solar", SPACE, 4), new Info("planet", SPACE, 8), new Info("wormhole", SPACE, 4),
            new Info("mountains", NATURE, 8), new Info("forest", NATURE, 8), new Info("greatwave", NATURE, 8), new Info("waterfall", NATURE, 4),
            new Info("snowfall", NATURE, 8), new Info("desert", NATURE, 0), new Info("fireflies", NATURE, 8), new Info("autumn", NATURE, 8),
            new Info("volcano", NATURE, 8), new Info("beach", NATURE, 8),
            new Info("dragoneye", BEASTS, 8), new Info("dragonscale", BEASTS, 8), new Info("phoenix", BEASTS, 8), new Info("koi", BEASTS, 8),
            new Info("butterfly", BEASTS, 8), new Info("wolf", BEASTS, 8), new Info("skull", BEASTS, 8), new Info("spider", BEASTS, 0),
            new Info("snake", BEASTS, 0), new Info("cat", BEASTS, 8), new Info("ghost", BEASTS, 8), new Info("jellyfish", BEASTS, 8), new Info("bats", BEASTS, 8),
            new Info("crown", EMBLEMS, 8), new Info("swords", EMBLEMS, 8), new Info("shield", EMBLEMS, 0), new Info("yinyang", EMBLEMS, 8),
            new Info("bolt", EMBLEMS, 8), new Info("heart", EMBLEMS, 8), new Info("rose", EMBLEMS, 0), new Info("diamond", EMBLEMS, 8),
            new Info("star", EMBLEMS, 8), new Info("spade", EMBLEMS, 0), new Info("compass", EMBLEMS, 8), new Info("royal", EMBLEMS, 0),
            new Info("runes", MAGIC, 8), new Info("portal", MAGIC, 4), new Info("circle", MAGIC, 8), new Info("crystals", MAGIC, 8),
            new Info("voidrift", MAGIC, 8), new Info("soulfire", MAGIC, 4), new Info("potion", MAGIC, 8), new Info("ember", MAGIC, 8),
            new Info("circuit", TECH, 8), new Info("hologram", TECH, 8), new Info("glitch", TECH, 8), new Info("equalizer", TECH, 8),
            new Info("heartbeat", TECH, 8), new Info("radar", TECH, 8), new Info("city", TECH, 8), new Info("tunnel", TECH, 4),
            new Info("marble", PATTERNS, 0), new Info("marblegold", PATTERNS, 0), new Info("camo", PATTERNS, 0), new Info("tiger", PATTERNS, 0),
            new Info("leopard", PATTERNS, 0), new Info("damask", PATTERNS, 0), new Info("artdeco", PATTERNS, 0), new Info("seigaiha", PATTERNS, 0),
            new Info("tartan", PATTERNS, 0), new Info("honeycomb", PATTERNS, 8), new Info("topo", PATTERNS, 0), new Info("stainedglass", PATTERNS, 0),
            new Info("chrome", PATTERNS, 4), new Info("opal", PATTERNS, 4), new Info("oilslick", PATTERNS, 4), new Info("candy", PATTERNS, 0)};

    private CapeArt() {
    }

    static int color(String id, float x, float y, float t) {
        float u = x * 10, v = y * 16;
        return switch (id) {
            case "nebula" -> nebula(u, v, t);
            case "saturn" -> saturn(u, v, t);
            case "eclipse" -> eclipse(u, v, t);
            case "moonphase" -> moonphase(u, v);
            case "meteor" -> meteor(u, v, t);
            case "constellation" -> constellation(u, v, t);
            case "solar" -> solar(u, v, t);
            case "planet" -> planet(u, v, t);
            case "wormhole" -> wormhole(u, v, t);
            case "mountains" -> mountains(u, v, t);
            case "forest" -> forest(u, v, t);
            case "greatwave" -> greatwave(u, v, t);
            case "waterfall" -> waterfall(u, v, t);
            case "snowfall" -> snowfall(u, v, t);
            case "desert" -> desert(u, v);
            case "fireflies" -> fireflies(u, v, t);
            case "autumn" -> autumn(u, v, t);
            case "volcano" -> volcano(u, v, t);
            case "beach" -> beach(u, v, t);
            case "dragoneye" -> dragoneye(u, v, t);
            case "dragonscale" -> dragonscale(u, v, t);
            case "phoenix" -> phoenix(u, v, t);
            case "koi" -> koi(u, v, t);
            case "butterfly" -> butterfly(u, v, t);
            case "wolf" -> wolf(u, v, t);
            case "skull" -> skull(u, v, t);
            case "spider" -> spider(u, v);
            case "snake" -> snake(u, v);
            case "cat" -> cat(u, v, t);
            case "ghost" -> ghost(u, v, t);
            case "jellyfish" -> jellyfish(u, v, t);
            case "bats" -> bats(u, v, t);
            case "crown" -> crown(u, v, t);
            case "swords" -> swords(u, v, t);
            case "shield" -> shield(u, v);
            case "yinyang" -> yinyang(u, v, t);
            case "bolt" -> bolt(u, v, t);
            case "heart" -> heart(u, v, t);
            case "rose" -> rose(u, v);
            case "diamond" -> diamond(u, v, t);
            case "star" -> star(u, v, t);
            case "spade" -> spade(u, v);
            case "compass" -> compass(u, v, t);
            case "royal" -> royal(u, v);
            case "runes" -> runes(u, v, t);
            case "portal" -> portal(u, v, t);
            case "circle" -> circle(u, v, t);
            case "crystals" -> crystals(u, v, t);
            case "voidrift" -> voidrift(u, v, t);
            case "soulfire" -> soulfire(u, v, t);
            case "potion" -> potion(u, v, t);
            case "ember" -> ember(u, v, t);
            case "circuit" -> circuit(u, v, t);
            case "hologram" -> hologram(u, v, t);
            case "glitch" -> glitch(u, v, t);
            case "equalizer" -> equalizer(u, v, t);
            case "heartbeat" -> heartbeat(u, v, t);
            case "radar" -> radar(u, v, t);
            case "city" -> city(u, v, t);
            case "tunnel" -> tunnel(u, v, t);
            case "marble" -> marble(u, v, false);
            case "marblegold" -> marble(u, v, true);
            case "camo" -> camo(u, v);
            case "tiger" -> tiger(u, v);
            case "leopard" -> leopard(u, v);
            case "damask" -> damask(u, v);
            case "artdeco" -> artdeco(u, v);
            case "seigaiha" -> seigaiha(u, v);
            case "tartan" -> tartan(u, v);
            case "honeycomb" -> honeycomb(u, v, t);
            case "topo" -> topo(u, v);
            case "stainedglass" -> stainedglass(u, v);
            case "chrome" -> chrome(u, v, t);
            case "opal" -> opal(u, v, t);
            case "oilslick" -> oilslick(u, v, t);
            default -> candy(u, v);
        };
    }

    // ── kosmos ──

    private static int nebula(float u, float v, float t) {
        float wx = fbm(u * 0.35f + t * 0.03f, v * 0.35f), wy = fbm(u * 0.35f + 7, v * 0.35f - t * 0.03f);
        float n = fbm(u * 0.45f + wx * 3, v * 0.45f + wy * 3), m = fbm(u * 0.6f - wy * 2.5f + 20, v * 0.6f + wx * 2);
        int c = lerp(0x05030F, 0x2A0F55, n * 1.4f);
        c = lerp(c, 0xE0418F, sm(0.45f, 0.8f, n) * 0.85f);
        c = lerp(c, 0x33C7E8, sm(0.52f, 0.85f, m) * 0.8f);
        c = lerp(c, 0xFFE9C9, sm(0.68f, 0.9f, n * 0.6f + m * 0.45f));
        return stars(c, u, v, 0.02f, t);
    }

    private static int saturn(float u, float v, float t) {
        int c = stars(lerp(0x070817, 0x1B1440, v / 16), u, v, 0.022f, t);
        float cx = u - 5, cy = v - 7.6f, ca = 0.906f, sa = -0.423f, rx = cx * ca + cy * sa, ry = -cx * sa + cy * ca;
        float r = len(cx, cy), ring = len(rx, ry * 3.4f);
        c = lerp(c, 0xE8A85A, (float) Math.exp(-Math.max(0, r - 2.3f) * 1.1f) * 0.22f);
        int rc = lerp(0xF3D9A2, 0x9C7650, 0.5f + 0.5f * (float) Math.sin(ring * 13 + 1));
        float ra = ring > 2.95f && ring < 4.55f ? (Math.abs(ring - 3.85f) < 0.09f ? 0.15f : 0.95f) * Math.min(1, (4.55f - ring) * 6) : 0;
        boolean front = ry > 0;
        if (!front) c = lerp(c, rc, ra * 0.8f);
        if (r < 2.4f) {
            float band = 0.5f + 0.5f * (float) Math.sin(ry * 5 + 0.5f * noise(rx * 1.4f + t * 0.35f, ry * 3));
            float light = clamp(0.35f + (-cx * 0.55f - cy * 0.6f + (float) Math.sqrt(Math.max(0, 5.76f - r * r))) * 0.36f);
            int p = mul(lerp(0xC98A4B, 0xF6D79B, band), 0.25f + light * 0.95f);
            if (front && ring > 2.2f && ring < 2.95f) p = mul(p, 0.62f);
            c = lerp(c, p, aa(r - 2.35f));
        }
        return front ? lerp(c, rc, ra) : c;
    }

    private static int eclipse(float u, float v, float t) {
        float cx = u - 5, cy = v - 7.2f, r = len(cx, cy), an = (float) Math.atan2(cy, cx);
        float ray = noise(an * 3.2f + 9, t * 0.35f) * 0.6f + noise(an * 9 + 30, t * 0.6f) * 0.4f;
        int c = lerp(0x04040A, 0x14090B, v / 16);
        float cor = (float) Math.exp(-(r - 2.7f) * (1.25f - ray * 0.9f));
        if (r > 2.7f) {
            c = lerp(c, 0xFF7A2A, clamp(cor * 0.9f));
            c = lerp(c, 0xFFF2CF, clamp(cor * cor * cor * 1.1f));
            return stars(c, u, v, r > 4.4f ? 0.016f : 0, t);
        }
        float bead = band(len(cx - 1.9f, cy + 1.9f), 0.55f);
        return lerp(lerp(0x020203, 0x140C0A, sm(2.2f, 2.7f, r)), 0xFFF8E6, clamp(bead + band(r - 2.7f, 0.08f) * 0.9f));
    }

    private static int moonphase(float u, float v) {
        int c = stars(lerp(0x0B1026, 0x1D2550, v / 16), u, v, 0.012f, 1);
        // pięć faz na łuku i duży księżyc pod nimi
        for (int i = 0; i < 5; i++) {
            float ax = 1.5f + i * 1.75f, ay = 3.6f - 1.1f * (float) Math.sin(Math.PI * i / 4), dx = u - ax, dy = v - ay, d = len(dx, dy);
            if (d > 0.78f) continue;
            float k = (i - 2) / 2f, edge = k * (float) Math.sqrt(Math.max(0, 0.45f - dy * dy));
            boolean lit = i == 2 || (i < 2 ? dx > -edge * 1f - 0.0f : dx < -edge);
            c = lerp(c, lit ? 0xF1ECD8 : 0x2C355F, aa(d - 0.68f));
        }
        float dx = u - 5, dy = v - 9.8f, d = len(dx, dy);
        c = lerp(c, 0xAEBBFF, (float) Math.exp(-Math.max(0, d - 2.9f) * 1.1f) * 0.35f);
        if (d < 3.1f) {
            float n = fbm(dx * 0.8f + 4, dy * 0.8f + 2), crater = 0;
            for (int i = 0; i < 9; i++) {
                float qx = (hash(i, 41) - 0.5f) * 4.6f, qy = (hash(i, 42) - 0.5f) * 4.6f, rr = 0.25f + hash(i, 43) * 0.5f, q = len(dx - qx, dy - qy);
                if (q < rr) crater += 0.18f * (1 - q / rr) + (q > rr * 0.75f ? -0.22f : 0);
            }
            int m = lerp(0xF6F1DF, 0xB6B2B8, clamp((n - 0.35f) * 1.8f + crater));
            m = mul(m, clamp(0.5f + (float) Math.sqrt(Math.max(0, 9 - d * d)) * 0.19f));
            c = lerp(c, m, aa(d - 3f));
        }
        return c;
    }

    private static int meteor(float u, float v, float t) {
        int c = stars(lerp(0x050A1E, 0x3A2468, v / 16), u, v, 0.014f, t);
        for (int i = 0; i < 7; i++) {
            float sp = 0.16f + hash(i, 51) * 0.2f, p = fract(t * sp + hash(i, 52)), hx = 12 - p * 16 + (hash(i, 53) - 0.5f) * 9, hy = p * 22 - 4 + (hash(i, 54) - 0.5f) * 5;
            // kierunek lotu (-0.58, 0.81), ogon ciągnie się wstecz
            float dx = u - hx, dy = v - hy, along = -(dx * -0.58f + dy * 0.81f), side = Math.abs(dx * 0.81f + dy * 0.58f), L = 3 + hash(i, 55) * 3;
            if (along > -0.4f && along < L) {
                float f = 1 - Math.max(0, along) / L, w = 0.05f + 0.15f * f;
                float a = (float) Math.exp(-side * side / (w * w)) * f * (along < 0 ? 1 + along * 2.5f : 1);
                c = lerp(c, lerp(0x6C8CFF, 0xFFF6DC, f * f), clamp(a));
            }
            c = lerp(c, 0xFFFFFF, band(len(dx, dy), 0.2f));
        }
        if (v > 13) {
            float ridge = 14.4f - 1.1f * noise(u * 0.7f, 3) - 0.4f * noise(u * 2.2f, 8);
            c = lerp(c, 0x070612, aa(ridge - v));
        }
        return c;
    }

    private static final float[] LION = {2, 3.2f, 3.6f, 2.4f, 5, 3.4f, 4.7f, 5.4f, 3.5f, 6.8f, 6.6f, 7.6f, 8.2f, 6.4f, 7.7f, 9.6f, 5.6f, 11.3f, 3, 12.6f, 2.3f, 9.8f};
    private static final int[] LION_LINES = {0, 1, 1, 2, 2, 3, 3, 4, 3, 5, 5, 6, 5, 7, 7, 8, 8, 9, 9, 10, 10, 4};

    private static int constellation(float u, float v, float t) {
        int c = lerp(0x061029, 0x0D2A4A, fbm(u * 0.4f, v * 0.4f) * 1.3f);
        c = stars(c, u, v, 0.03f, t);
        float line = 9;
        for (int i = 0; i < LION_LINES.length; i += 2) {
            int a = LION_LINES[i] * 2, b = LION_LINES[i + 1] * 2;
            line = Math.min(line, seg(u, v, LION[a], LION[a + 1], LION[b], LION[b + 1]));
        }
        c = lerp(c, 0x7FB4FF, band(line, 0.05f) * 0.75f + band(line, 0.22f) * 0.18f);
        for (int i = 0; i < LION.length; i += 2) {
            float dx = Math.abs(u - LION[i]), dy = Math.abs(v - LION[i + 1]), r = len(dx, dy), tw = 0.75f + 0.25f * (float) Math.sin(t * 2.2f + i * 1.7f);
            if (r > 1.3f) continue;
            float s = i % 4 == 0 ? 1 : 0.72f;
            c = lerp(c, 0xBFDBFF, clamp((float) Math.exp(-r * 3.2f / s) * 0.8f * tw));
            c = lerp(c, 0xFFFFFF, clamp(band(r, 0.15f * s) + (band(dx, 0.035f) * Math.max(0, 0.8f * s - dy) + band(dy, 0.035f) * Math.max(0, 0.8f * s - dx)) * 1.3f * tw));
        }
        return c;
    }

    private static int solar(float u, float v, float t) {
        float cx = u - 5, cy = v - 16.5f, r = len(cx, cy), an = (float) Math.atan2(cy, cx);
        if (r < 8) {
            float n = fbm(u * 0.9f + t * 0.12f, v * 0.9f - t * 0.1f), g = fbm(u * 2.2f - t * 0.2f + n * 2, v * 2.2f + n * 2);
            int c = lerp(0xB32300, 0xFF8A12, g * 1.3f);
            c = lerp(c, 0xFFE68A, sm(0.52f, 0.8f, g));
            return lerp(c, 0xFFF3C0, sm(7.3f, 8, r) * 0.8f);
        }
        float ray = noise(an * 14 + 3, r * 0.5f - t * 0.7f) * 0.55f + noise(an * 30, r * 0.3f - t) * 0.45f, d = r - 8;
        int c = lerp(0x5A1405, 0x0A0306, clamp(d / 6));
        c = lerp(c, 0xFF6A14, clamp((float) Math.exp(-d * (0.95f - ray * 0.6f)) * 1.1f));
        c = lerp(c, 0xFFE9A8, (float) Math.exp(-d * 3.2f));
        // protuberancja
        float loop = Math.abs(len(cx + 1.6f, cy + 8.2f) - 1.7f + 0.2f * noise(an * 20, t)), l2 = Math.abs(len(cx - 2.5f, cy + 7.4f) - 1.1f);
        c = lerp(c, 0xFFB23E, clamp(band(loop, 0.16f) * 0.95f + band(l2, 0.12f) * 0.8f));
        return stars(c, u, v, d > 4 ? 0.01f : 0, t);
    }

    private static int planet(float u, float v, float t) {
        int c = stars(lerp(0x03060F, 0x0A1430, v / 16), u, v, 0.022f, t);
        float cx = u - 5, cy = v - 8.4f, r = len(cx, cy), R = 3.9f;
        float light = clamp((-cx * 0.62f - cy * 0.5f) / R * 0.9f + 0.55f);
        c = lerp(c, 0x4DB2FF, (float) Math.exp(-Math.max(0, r - R) * 2) * 0.75f * light);
        if (r < R + 0.1f) {
            float z = (float) Math.sqrt(Math.max(0, R * R - r * r)), lon = (float) Math.atan2(cx, z) * 2.4f + t * 0.16f, lat = cy * 0.75f;
            float land = fbm(lon * 1.2f + 10, lat * 1.2f + 4), cloud = fbm(lon * 1.7f + 40 + t * 0.05f, lat * 2.6f);
            int p = lerp(0x0A2F78, 0x1F74C9, land * 1.6f);
            if (land > 0.51f) p = lerp(0x2E7D3A, 0xB39A5C, (land - 0.51f) * 5);
            if (Math.abs(cy) > 3.1f - noise(lon * 2, 5) * 0.5f) p = 0xEAF4FF;
            p = lerp(p, 0xFFFFFF, sm(0.54f, 0.72f, cloud) * 0.85f);
            float shade = clamp((-cx * 0.62f - cy * 0.5f + z * 0.62f) / R);
            int q = mul(p, 0.07f + shade * 1.05f);
            // światła miast po ciemnej stronie
            if (land > 0.52f && shade < 0.12f && hash((int) (lon * 16), (int) (lat * 16)) > 0.8f) q = 0xFFC465;
            q = lerp(q, 0x8FD4FF, sm(R * 0.8f, R, r) * 0.55f * light);
            c = lerp(c, q, aa(r - R));
        }
        return c;
    }

    private static int wormhole(float u, float v, float t) {
        float cx = u - 5, cy = v - 8, r = len(cx, cy) + 0.02f, an = (float) Math.atan2(cy, cx), dep = 5 / r;
        float s = (float) Math.sin(an * 3 + dep * 1.4f - t * 1.8f), n = noise(an * 2 + dep * 0.6f + 9, dep * 1.2f - t * 1.6f);
        int c = lerp(0x0A0430, 0x3B1FD0, clamp(s * 0.35f + n * 0.8f));
        c = lerp(c, 0x27E0FF, clamp(sm(0.55f, 1, s * 0.5f + n * 0.75f)));
        c = lerp(c, 0xF25CFF, sm(0.62f, 0.95f, n) * 0.6f);
        return lerp(c, 0xFFFFFF, clamp((float) Math.exp(-r * 1.15f) * 1.5f));
    }

    // ── natura ──

    private static int mountains(float u, float v, float t) {
        int c = v < 9 ? lerp(0x1C2A5E, 0xE88B9C, v / 9) : 0xF6C79B;
        c = lerp(c, 0xFFE2B8, band(v - 8.6f, 1.7f) * 0.8f);
        float sun = len(u - 6.6f, v - 6.4f);
        c = lerp(c, 0xFFF0CF, (float) Math.exp(-Math.max(0, sun - 1.05f) * 1.3f) * 0.6f);
        c = lerp(c, 0xFFFBEA, aa(sun - 1.05f));
        // cztery pasma szczytów: dalsze jaśniejsze i we mgle
        for (int i = 0; i < 4; i++) {
            float f = i / 3f, w = 3.1f - i * 0.25f, base = 9.6f + i * 1.75f, h = 99, px = 0;
            int cell = (int) Math.floor(u / w);
            for (int k = cell - 1; k <= cell + 1; k++) {
                float x = (k + 0.25f + 0.5f * hash(k, 240 + i)) * w, top = base - 1.6f - 2.3f * hash(k, 250 + i), y = top + Math.abs(u - x) * 1.25f;
                if (y < h) {
                    h = y;
                    px = x;
                }
            }
            h += 0.22f * noise(u * 3.1f, i * 5);
            if (v < h) continue;
            float peak = h - Math.abs(u - px) * 1.25f, side = u - px + 0.35f * (noise(v * 2.2f, i * 7) - 0.5f);
            int m = lerp(0xA9709A, 0x15162E, f);
            m = side > 0 ? mul(m, 0.78f) : lerp(m, 0xFFC9B0, 0.12f * (1 - f));
            if (i < 3 && v < peak + 1.25f + 0.55f * (float) Math.sin(u * 5 + i)) m = lerp(side < 0 ? 0xFFF4EC : 0xB79CC4, m, f * 0.35f);
            c = lerp(m, 0xF2BBA0, (1 - f) * 0.5f * clamp((v - h) / 3.2f));
        }
        for (int k = 0; k < 3; k++) {
            float bx = fract(t * 0.025f + k * 0.13f) * 14 - 2, by = 4 + k * 0.7f + 0.2f * (float) Math.sin(t + k), dx = Math.abs(u - bx), fl = 0.35f + 0.25f * (float) Math.sin(t * 7 + k * 2);
            if (dx < 0.5f && Math.abs(v - by + dx * fl) < 0.07f) c = 0x2A1D3D;
        }
        return c;
    }

    private static int forest(float u, float v, float t) {
        int c = lerp(0x0C2B33, 0x9ED6B8, clamp((v - 1) / 11));
        float moon = len(u - 3, v - 3.4f);
        c = lerp(c, 0xE9FFE9, (float) Math.exp(-Math.max(0, moon - 1.1f) * 0.8f) * 0.45f);
        c = lerp(c, 0xF6FFF2, aa(moon - 1.1f));
        for (int i = 0; i < 4; i++) {
            float w = 2.5f - i * 0.15f, sh = i * 0.77f, cell = (float) Math.floor((u + sh) / w * 1.35f), lx = (u + sh) / w * 1.35f - cell - 0.5f;
            float top = 5.6f + i * 2f + (hash((int) cell, 60 + i) - 0.5f) * 2.4f, dv = v - top;
            // świerk: ząbkowany trójkąt
            float tier = fract(dv * 0.95f), half = Math.min(0.62f, dv * 0.085f + tier * 0.14f);
            if (dv > 0 && Math.abs(lx) < half || v > 13.6f + i * 0.7f) c = lerp(0x4E8C7C, 0x061A18, (i + 0.4f) / 3.4f);
            c = lerp(c, 0xBDEBD0, band(v - (9.2f + i * 1.9f) - 0.3f * (float) Math.sin(u * 0.8f + t * 0.3f + i), 0.75f) * 0.28f * (1 - i * 0.24f));
        }
        return c;
    }

    private static int greatwave(float u, float v, float t) {
        int c = lerp(0xF3E3C3, 0xE8C9A0, v / 16);
        float sun = len(u - 7, v - 3.4f);
        c = lerp(c, 0xD8412F, aa(sun - 1.5f));
        // góra w oddali
        float m = 9.4f - Math.max(0, 2.2f - Math.abs(u - 7.3f) * 0.95f);
        if (v > m && v < 11) c = v < m + 0.65f + 0.2f * (float) Math.sin(u * 9) ? 0xFFFFFF : 0x6E89A8;
        // zawijająca się fala
        float sway = 0.18f * (float) Math.sin(t * 1.2f), cx = u - 4.3f - sway, cy = v - 7.6f, r = len(cx, cy), an = (float) Math.atan2(cy, cx);
        float spiral = r - (1.1f + (an + 3.1416f) * 0.42f);
        boolean body = u < 4.3f + sway && v > 7.6f - 3.75f * (float) Math.sqrt(Math.max(0, 1 - cx * cx / 21)) || v > 10.6f + 0.8f * (float) Math.sin(u * 0.9f + 1.2f + t * 0.8f);
        boolean curl = r < 3.6f && spiral > 0 && cy < 1.4f && u < 7.5f && !(cx > 0 && cy > 0);
        boolean hole = r < 3.4f && spiral < 0 && cy < 2.4f;
        if ((body || curl) && !(hole && cx > -1.4f)) {
            float str = (float) Math.sin((r + an * 0.35f) * 7.5f);
            c = str > 0.25f ? 0x1B4F86 : str > -0.35f ? 0x2F79B5 : 0xDFF1F5;
            if (v > 10.8f) {
                float s2 = (float) Math.sin(v * 5.5f + 1.3f * (float) Math.sin(u * 1.1f + t));
                c = s2 > 0.5f ? 0xDFF1F5 : s2 > -0.2f ? 0x2F79B5 : 0x163F70;
            }
            float foam = curl ? Math.abs(spiral) : 9, edge = v - (7.6f - 3.75f * (float) Math.sqrt(Math.max(0, 1 - cx * cx / 21)));
            float bub = noise(u * 4, v * 4) * 0.7f;
            if (foam < 0.25f + bub * 0.6f || edge < 0.35f + bub * 0.7f && u < 4.6f) c = 0xFDFBF4;
        } else {
            float sx = u * 3, sy = v * 3 - t * 0.6f;
            if (v < 9 && u > 3.5f && r > 1.6f && r < 5 && hash((int) Math.floor(sx), (int) Math.floor(sy)) > 0.93f && len(fract(sx) - 0.5f, fract(sy) - 0.5f) < 0.28f) c = 0xFFFFFF;
        }
        return c;
    }

    private static int waterfall(float u, float v, float t) {
        float d = Math.abs(u - 5 - 0.35f * (float) Math.sin(v * 0.6f)), w = 1.7f + v * 0.05f;
        float rock = noise(u * 1.3f, v * 0.9f) * 0.6f + noise(u * 3, v * 2.4f) * 0.4f;
        int c = lerp(0x14231D, 0x4E6B52, rock);
        if (noise(u * 2.4f + 9, v * 2) > 0.62f) c = lerp(c, 0x3FA24B, 0.8f);
        if (d < w && v < 13) {
            float f = noise(u * 4.5f, v * 0.9f - t * 5) * 0.6f + noise(u * 9, v * 1.4f - t * 7) * 0.4f;
            c = lerp(lerp(0x2E8FB8, 0xBDF0FF, f), 0xFFFFFF, sm(0.62f, 0.85f, f));
            c = lerp(c, 0x1C5F7C, sm(w - 0.5f, w, d) * 0.6f);
        }
        if (v > 12.4f) {
            float pool = 0.5f + 0.5f * (float) Math.sin(len(u - 5, (v - 13) * 2.4f) * 4 - t * 5);
            c = lerp(c, lerp(0x0F5570, 0x57C4DE, pool * 0.7f), aa(12.9f - v));
        }
        float mist = fbm(u * 0.7f, v * 0.7f + t * 0.5f) * band(v - 12.6f, 1.8f) * band(u - 5, 3.2f);
        return lerp(c, 0xF2FEFF, clamp(mist * 1.7f));
    }

    private static int snowfall(float u, float v, float t) {
        int c = lerp(0x0F1D3A, 0x6D8FBF, v / 13);
        // domek w śniegu
        float hill = 12.2f + 0.7f * (float) Math.sin(u * 0.6f + 0.6f);
        float ax = Math.abs(u - 6.2f);
        if (v > 10.4f && v < 13 && ax < 1.45f) {
            c = 0x4A2E22;
            if (Math.abs(ax - 0.65f) < 0.36f && v > 11 && v < 11.8f) c = Math.abs(ax - 0.65f) < 0.05f || Math.abs(v - 11.4f) < 0.05f ? 0x4A2E22 : 0xFFCF6B;
        }
        float roof = 10.7f - (1.9f - ax) * 0.85f;
        if (ax < 1.95f && v > roof && v < 10.75f) c = v < roof + 0.45f ? 0xF4FAFF : 0x6B3A2A;
        if (v > 8.9f && v < 9.9f && Math.abs(u - 7) < 0.22f) c = v < 9.1f ? 0xF4FAFF : 0x5A3528;
        float sm = len(u - 7.1f - 0.4f * (8.7f - v) * 0.35f - 0.15f * (float) Math.sin(v * 2 + t), 0);
        if (v < 8.9f && v > 5.5f) c = lerp(c, 0xDCE6F5, band(sm, 0.12f + (8.9f - v) * 0.12f) * 0.45f * (v - 5.5f) / 3.4f);
        for (int i = 0; i < 2; i++) {
            float tx = Math.abs(u - (1.5f + i * 1.6f)), tv = v - (7.6f + i * 1.3f);
            if (tv > 0 && v < 13.2f && tx < tv * 0.17f + fract(tv * 0.9f) * 0.3f) c = fract(tv * 0.9f) < 0.3f ? 0xEAF4FF : 0x1E4A46;
        }
        c = lerp(c, lerp(0xFFFFFF, 0xB9CDEB, (v - hill) / 4), aa(hill - v));
        for (int l = 0; l < 3; l++) {
            float s = 1.3f - l * 0.32f, gx = u * s + 0.5f * (float) Math.sin(t * 0.6f + v * 0.4f + l * 2), gy = v * s - t * (1.5f - l * 0.35f);
            int ix = (int) Math.floor(gx), iy = (int) Math.floor(gy);
            float hx = 0.2f + 0.6f * hash(ix + l * 91, iy), hy = 0.2f + 0.6f * hash(ix, iy + l * 57);
            c = lerp(c, 0xFFFFFF, clamp(1.4f - len(gx - ix - hx, gy - iy - hy) / (0.07f + l * 0.03f)) * 0.95f);
        }
        return c;
    }

    private static int desert(float u, float v) {
        int c = v < 8.5f ? lerp(0x3E2C73, 0xFF9C5B, v / 8.5f) : 0xFFB56B;
        float sun = len(u - 5, v - 7.6f);
        c = lerp(c, 0xFFE8A8, (float) Math.exp(-Math.max(0, sun - 2) * 0.9f) * 0.5f);
        c = lerp(c, 0xFFF3C4, aa(sun - 2));
        // piramidy
        for (int i = 0; i < 2; i++) {
            float px = i == 0 ? 2.5f : 7.4f, top = i == 0 ? 6.4f : 7.8f, dv = v - top, dx = u - px;
            if (dv > 0 && Math.abs(dx) < dv * 0.95f && v < 11) c = mul(dx < dv * 0.18f ? 0xE09A52 : 0x8E4F35, fract(dv * 1.7f) < 0.12f ? 0.86f : 1);
        }
        for (int i = 0; i < 4; i++) {
            float h = 10 + i * 1.6f + 0.75f * (float) Math.sin(u * (0.55f + i * 0.07f) + i * 2.4f), d = v - h;
            if (d < 0) continue;
            float slope = (float) Math.cos(u * (0.55f + i * 0.07f) + i * 2.4f);
            c = lerp(lerp(0xF2AA5E, 0x9C4F2E, i / 3.4f), slope > 0 ? 0xFFD08A : 0x6E3527, 0.38f * clamp(1.4f - d * 0.5f));
            c = mul(c, 0.96f + 0.05f * (float) Math.sin(d * 9 + u * 1.6f));
        }
        return c;
    }

    private static int fireflies(float u, float v, float t) {
        int c = lerp(0x071A1C, 0x174034, fbm(u * 0.5f, v * 0.5f));
        c = lerp(c, 0x020806, sm(9, 16, v) * 0.7f);
        // trawa
        float blade = 13.4f - 2.6f * hash((int) (u * 5), 71) * (1 - Math.abs(fract(u * 5) - 0.5f) * 1.7f) + 0.12f * (float) Math.sin(t + u * 3);
        for (int i = 0; i < 16; i++) {
            float fx = 5 + 4.6f * (float) Math.sin(t * (0.16f + hash(i, 72) * 0.2f) + i * 2.1f), fy = 7.5f + 6 * (float) Math.sin(t * (0.13f + hash(i, 73) * 0.17f) + i * 3.7f);
            float r = len(u - fx, v - fy);
            if (r > 2) continue;
            float on = 0.35f + 0.65f * clamp(0.5f + (float) Math.sin(t * (1 + hash(i, 74) * 1.6f) + i * 5));
            c = lerp(c, 0xD4FF5E, (float) Math.exp(-r * 2.6f) * 0.8f * on);
            c = lerp(c, 0xFFFFE0, aa(r - 0.12f) * on);
        }
        return v > blade ? lerp(c, 0x03110D, 0.85f) : c;
    }

    private static int autumn(float u, float v, float t) {
        int c = lerp(0x4A1A14, 0xC65A1E, fbm(u * 0.45f, v * 0.45f + 3) * 1.25f);
        c = lerp(c, 0xFFC469, band(u - v * 0.4f - 1, 1.6f) * 0.35f);
        for (int i = 0; i < 15; i++) {
            float sp = 0.5f + hash(i, 81) * 0.6f, py = fract(t * sp * 0.07f + hash(i, 82)) * 19 - 1.5f, px = hash(i, 83) * 10 + 0.9f * (float) Math.sin(t * 0.9f + i * 1.9f);
            float a = t * (hash(i, 84) - 0.5f) * 2.4f + i, ca = (float) Math.cos(a), sa = (float) Math.sin(a), s = 0.62f + hash(i, 85) * 0.55f;
            float dx = u - px, dy = v - py;
            if (dx * dx + dy * dy > 2.4f) continue;
            float lx = (dx * ca + dy * sa) / s, ly = (-dx * sa + dy * ca) / s, r = len(lx, ly), an = (float) Math.atan2(lx, -ly);
            // liść klonu: pięć palców i ogonek
            float lob = 0.42f + 0.5f * (float) Math.pow(Math.abs(Math.cos(an * 2.5f)), 0.7f) * (Math.abs(an) > 2.5f ? 0.35f : 1);
            int leaf = switch (i % 4) {
                case 0 -> 0xE8432A;
                case 1 -> 0xF59A23;
                case 2 -> 0xFFCB3D;
                default -> 0xB3261E;
            };
            if (r < lob) c = lerp(leaf, 0x5A1710, band((float) Math.sin(an * 2.5f) * r, 0.05f) * 0.5f);
            else if (Math.abs(lx) < 0.05f && ly > 0 && ly < 1.05f) c = 0x5A2A14;
        }
        return c;
    }

    private static int volcano(float u, float v, float t) {
        int c = lerp(0x12060E, 0x5A1710, v / 13);
        float smoke = fbm(u * 0.55f + t * 0.06f, v * 0.55f + t * 0.35f) * sm(9, 1, v);
        c = lerp(c, 0x2C2328, clamp(smoke * 1.4f));
        float a = Math.abs(u - 5), glow = len(u - 5, (v - 7) * 0.8f);
        c = lerp(c, 0xFF5A1C, (float) Math.exp(-glow * 0.75f) * (0.75f + 0.15f * (float) Math.sin(t * 3)));
        for (int i = 0; i < 16; i++) {
            float p = fract(t * (0.35f + hash(i, 91) * 0.3f) + hash(i, 92)), vx = (hash(i, 93) - 0.5f) * 7, x = 5 + vx * p, y = 7 - (9 + hash(i, 94) * 5) * p + 13 * p * p;
            c = lerp(c, lerp(0xFFF0B0, 0xFF3D0A, p), clamp(band(len(u - x, v - y), 0.13f) * 1.3f * (1 - p * 0.6f)));
        }
        float side = 1.15f + (v - 7) * 0.5f + 0.35f * noise(v * 1.6f, u < 5 ? 3 : 8);
        if (v > 7 && a < side) {
            c = lerp(0x20130F, 0x3B241B, noise(u * 3, v * 3));
            c = mul(c, u < 5 ? 1.25f : 0.8f);
            // strumienie lawy
            float s1 = Math.abs(u - 5 - 0.5f * (float) Math.sin(v * 1.1f)), s2 = Math.abs(u - 5 - (v - 7) * 0.32f - 0.3f * (float) Math.sin(v * 1.7f)), s3 = Math.abs(u - 5 + (v - 7) * 0.36f + 0.25f * (float) Math.sin(v * 1.4f + 2));
            float s = Math.min(s1, Math.min(s2 + Math.max(0, v - 12) * 0.12f, s3)), fl = 0.65f + 0.35f * noise(u * 3, v * 1.4f - t * 1.6f);
            c = lerp(c, 0xFF4A10, clamp((float) Math.exp(-s * 3.4f) * 0.9f));
            c = lerp(c, 0xFFD75E, band(s, 0.16f) * fl);
        }
        return c;
    }

    private static int beach(float u, float v, float t) {
        int c = v < 8.6f ? lerp(0x2B3A8F, 0xFF8E7A, v / 8.6f) : lerp(0xFF9E86, 0x1C5C8E, (v - 8.6f) / 3.6f);
        c = lerp(c, 0xFFD36E, band(v - 8, 2.2f) * 0.55f);
        float sun = len(u - 6.4f, v - 7.2f);
        if (v < 8.6f) c = lerp(c, 0xFFF0B8, clamp(aa(sun - 1.4f) + (float) Math.exp(-Math.max(0, sun - 1.4f)) * 0.3f));
        else if (v < 12.6f) {
            float rip = (float) Math.sin(v * 9 + 1.6f * (float) Math.sin(u * 1.6f + t * 1.3f) - t * 1.6f);
            c = lerp(c, 0xFFE9A8, band(u - 6.4f, 0.7f + (v - 8.6f) * 0.35f) * (rip > 0 ? 0.85f : 0.2f));
            if (rip > 0.93f) c = lerp(c, 0xFFFFFF, 0.35f);
        }
        float shore = 12.3f + 0.35f * (float) Math.sin(u * 0.9f + 1) + 0.28f * (float) Math.sin(t * 0.8f);
        if (v > shore) c = v < shore + 0.28f ? 0xFFFFFF : lerp(v < shore + 0.9f ? 0xA47B55 : 0xE6C08A, 0xC79A66, noise(u * 7, v * 7) * 0.6f);
        // palma
        float tx = 1.9f + 0.045f * (14 - v) * (14 - v) * 0.55f + 0.05f * (float) Math.sin(t) * (14 - v) * 0.2f;
        if (v > 4.6f && v < 14.2f && Math.abs(u - tx) < 0.16f + (v - 4.6f) * 0.016f) c = fract(v * 1.8f) < 0.18f ? 0x1B0F17 : 0x2E1A22;
        float hx = 4.05f + 0.09f * (float) Math.sin(t), hy = 4.6f;
        for (int i = 0; i < 7; i++) {
            float a = -3.4f + i * 0.62f + 0.05f * (float) Math.sin(t * 1.3f + i), dx = u - hx, dy = v - hy, al = dx * (float) Math.cos(a) + dy * (float) Math.sin(a), ac = -dx * (float) Math.sin(a) + dy * (float) Math.cos(a);
            float droop = ac - (Math.cos(a) > 0 ? 1 : -1) * al * al * 0.085f;
            if (al > 0 && al < 3.1f && Math.abs(droop) < 0.32f * (float) Math.sin(al / 3.1f * 3.0f) * (0.55f + 0.45f * fract(al * 4))) c = 0x1D1A2C;
        }
        return c;
    }

    // ── stworzenia ──

    /** Rzędy łusek jak dachówki: czubki w dół, wyższy rząd zachodzi na niższy. */
    private static int scales(float u, float v, float s, int dark, int light, int edge) {
        float gy = v * s * 1.7f;
        int row = (int) Math.floor(gy);
        for (int r = row - 1; r <= row; r++) {
            float lx = fract(u * s + ((r & 1) == 0 ? 0 : 0.5f)) - 0.5f, ly = (gy - r) * 0.59f, d = len(lx, ly * (0.72f + 0.35f * Math.abs(lx)));
            if (d > 0.52f) continue;
            float f = d / 0.52f;
            int c = lerp(dark, light, clamp(0.12f + ly * 0.95f - lx * 0.35f));
            c = lerp(c, lerp(light, 0xFFFFFF, 0.35f), band(f - 0.8f, 0.09f) * (lx < 0.1f ? 0.5f : 0.15f));
            c = lerp(c, edge, band(lx, 0.025f) * 0.35f);
            return lerp(c, edge, sm(0.88f, 1, f) * 0.95f);
        }
        return edge;
    }

    private static int dragoneye(float u, float v, float t) {
        float cx = u - 5, cy = v - 8, lid = 2.35f * (1 - cx * cx / 17.6f) * (t % 6.5f < 0.18f ? 0.25f : 1);
        int c = scales(u, v, 1.05f, 0x17090B, 0x7A1B16, 0x2B0A0A);
        c = mul(c, 0.55f + 0.5f * noise(u * 0.8f, v * 0.8f));
        float d = Math.abs(cy) - lid;
        c = lerp(c, 0x0A0304, clamp(1.2f - d * 0.9f));
        c = lerp(c, 0xFF7A1C, (float) Math.exp(-Math.max(0, d) * 1.4f) * 0.35f);
        if (d < 0.1f && Math.abs(cx) < 4.2f) {
            float r = len(cx, cy), an = (float) Math.atan2(cy, cx), fib = noise(an * 9 + 20, r * 1.1f) * 0.6f + noise(an * 22 + 50, r * 2) * 0.4f;
            int e = lerp(0xFFE45A, 0xE04A08, clamp(r / 2.7f + (fib - 0.5f) * 0.9f));
            e = lerp(e, 0x4A0D04, sm(2.2f, 3.1f, r));
            e = lerp(e, 0xFFF6B0, band(r - 1.1f, 0.35f) * 0.35f * (0.8f + 0.2f * (float) Math.sin(t * 2)));
            float sl = Math.abs(cx) - (0.42f + 0.1f * (float) Math.sin(t * 0.9f)) * (float) Math.sqrt(Math.max(0, 1 - cy * cy / 5.6f));
            e = lerp(e, 0x080203, aa(sl));
            e = lerp(e, 0xFFFFFF, aa(len(cx - 0.75f, cy + 1) - 0.3f) * 0.95f);
            e = mul(e, clamp(0.45f + (lid - Math.abs(cy)) * 1.1f + (cy > 0 ? 0.25f : 0)));
            c = lerp(c, e, aa(d));
        }
        return c;
    }

    private static int dragonscale(float u, float v, float t) {
        float sweep = band(u * 0.6f + v - fract(t * 0.22f) * 30 + 4, 1.6f);
        int c = scales(u, v, 0.9f, 0x06251F, 0x22B488, 0x021310);
        c = lerp(c, 0x8CFFD9, sweep * 0.42f);
        return lerp(c, 0xF2D272, sm(0.62f, 0.8f, noise(u * 0.7f + 3, v * 0.7f)) * 0.35f);
    }

    private static int phoenix(float u, float v, float t) {
        int c = lerp(0x1A0410, 0x4A0E12, v / 16);
        float a = Math.abs(u - 5), fl = noise(u * 1.8f, v * 1.4f + t * 2.2f);
        c = lerp(c, 0xFF5A1C, (float) Math.exp(-len(a * 0.65f, (v - 7.4f) * 0.55f) * 0.85f) * 0.6f);
        float beat = 0.22f * (float) Math.sin(t * 2);
        // skrzydła: wachlarz piór
        for (int i = 0; i < 8; i++) {
            float an = -1.36f + i * 0.255f + beat * (1 - i * 0.05f), L = 5.7f - i * 0.36f, ox = 0.3f, oy = 7.2f;
            float dx = a - ox, dy = v - oy, al = dx * (float) Math.cos(an) + dy * (float) Math.sin(an), ac = -dx * (float) Math.sin(an) + dy * (float) Math.cos(an) + al * al * 0.028f;
            if (al < 0 || al > L) continue;
            float w = 0.44f * (float) Math.sqrt(Math.max(0, 1 - al / L)) * (0.55f + Math.min(1, al * 0.35f) * 0.6f), d = Math.abs(ac) - w;
            if (d < 0.05f) {
                int f = lerp(0xFFE86E, 0xE0260C, clamp(al / L * 1.05f + (fl - 0.5f) * 0.55f));
                c = lerp(c, lerp(f, 0xFFF7D0, band(ac, 0.05f) * 0.7f), aa(d));
            }
        }
        // ogon
        for (int i = 0; i < 3; i++) {
            float sx = i * 0.75f * clamp((v - 8.5f) / 4) + 0.28f * (float) Math.sin(v * 1.3f - t * 2.6f + i) * clamp((v - 9) / 4) * (i == 0 ? 0 : 1), end = 15.2f - i * 1.2f;
            if (v < 8.4f || v > end) continue;
            float d = Math.abs(a - sx) - 0.24f * (float) Math.sqrt((end - v) / (end - 8.4f)) - 0.02f;
            c = lerp(c, lerp(0xFFD54A, 0xF0360E, (v - 8.4f) / 6), aa(d));
            float eye = len(a - sx, v - end + 0.55f);
            c = lerp(c, eye < 0.2f ? 0x6A1FA8 : 0xFFE98A, aa(eye - 0.4f));
        }
        float body = len(a / 0.62f, (v - 7.7f) / 1.55f) - 1, head = len(u - 5, v - 5.3f) - 0.5f;
        c = lerp(c, lerp(0xFFF3B0, 0xFF7B1C, clamp((v - 5.5f) / 3.5f)), aa(body * 0.7f));
        c = lerp(c, 0xFFE07A, aa(head));
        for (int i = -1; i <= 1; i++) c = lerp(c, 0xFFC23A, band(seg(u, v, 5, 4.9f, 5 + i * 0.45f, 3.75f + Math.abs(i) * 0.25f), 0.07f));
        c = lerp(c, 0x3B0A06, aa(len(a - 0.2f, v - 5.25f) - 0.09f));
        // iskry
        for (int i = 0; i < 10; i++) {
            float p = fract(t * 0.22f + hash(i, 101)), x = hash(i, 102) * 10 + 0.4f * (float) Math.sin(t * 2 + i), y = 15 - p * 15;
            c = lerp(c, 0xFFC94D, clamp(band(len(u - x, v - y), 0.1f) * (1 - p) * 1.4f));
        }
        return c;
    }

    private static int koi(float u, float v, float t) {
        int c = lerp(0x0A3B4A, 0x0B6E78, fbm(u * 0.4f + t * 0.05f, v * 0.4f) * 1.2f);
        float ca = noise(u * 1.5f + t * 0.3f, v * 1.5f) - noise(u * 1.5f, v * 1.5f - t * 0.3f);
        c = lerp(c, 0x8FF0E6, band(ca, 0.035f) * 0.28f);
        // liście lilii
        for (int i = 0; i < 3; i++) {
            float lx = u - (i == 0 ? 1.7f : i == 1 ? 8.4f : 1.9f), ly = v - (i == 0 ? 2.2f : i == 1 ? 13.8f : 14.4f), r = len(lx, ly), an = (float) Math.atan2(ly, lx), R = 1.35f - i * 0.15f;
            if (r < R && Math.abs(an - 0.6f - i) > 0.22f) c = lerp(0x2E8B4F, 0x16603A, clamp(band((float) Math.sin(an * 5), 0.16f) * 0.7f + r * 0.2f));
        }
        float fx = len(u - 8.4f, v - 13.4f);
        if (fx < 0.75f) c = lerp(0xFFF0F6, 0xF26CA0, clamp(fx * 1.2f + 0.3f * (float) Math.sin(6 * (float) Math.atan2(v - 13.4f, u - 8.4f))));
        for (int i = 0; i < 2; i++) {
            float cx = u - 5, cy = (v - 8) * 0.82f, r = len(cx, cy), an = (float) Math.atan2(cy, cx) - t * 0.45f - i * 3.1416f;
            an = (float) (an - Math.floor(an / 6.2832f + 0.5f) * 6.2832f);
            float s = 0.95f - an; // 0 = pysk, 2 = ogon
            float sw = 0.16f * (float) Math.sin(s * 4 - t * 5) * s, off = r - 2.75f + sw;
            float sh = Math.abs(r - 2.95f + sw);
            if (s < 0 || s > 2.35f) continue;
            float w = s < 1.75f ? 0.72f * (float) Math.sqrt(Math.max(0, Math.sin(Math.min(1.75f, s) / 1.78f * 3.1416f))) * (1 - s * 0.24f) : 0.08f + (s - 1.75f) * 0.9f;
            if (sh < w) c = mul(c, 0.72f);
            // płetwy
            float fin = Math.abs(Math.abs(off) - 0.72f) - 0.42f * (1 - Math.abs(s - 0.62f) * 3.2f);
            if (Math.abs(s - 0.62f) < 0.3f && fin < 0) c = lerp(c, 0xFFE3D0, 0.75f);
            if (Math.abs(off) < w) {
                float p = noise(s * 3.2f + i * 13, off * 2.2f + 5);
                int f = i == 0 ? (p > 0.52f ? 0xF0481E : 0xFFF6EC) : p > 0.6f ? 0x1A1A22 : p > 0.42f ? 0xF7A21B : 0xFFF6EC;
                c = lerp(f, 0x7A3A2A, clamp(Math.abs(off) / Math.max(0.1f, w) - 0.7f) * 1.1f + (s > 1.75f ? 0.25f * fract(off * 9) : 0));
                if (s > 0.16f && s < 0.27f && Math.abs(Math.abs(off) - 0.28f) < 0.09f) c = 0x120A0A;
            }
        }
        return c;
    }

    private static int butterfly(float u, float v, float t) {
        int c = stars(lerp(0x0A0820, 0x1C1450, v / 16), u, v, 0.012f, t);
        float flap = 0.8f + 0.2f * (float) Math.sin(t * 2.4f), a = Math.abs(u - 5) / flap, y = v - 8;
        c = lerp(c, 0x2C7BFF, (float) Math.exp(-len(a * 0.7f, y * 0.6f) * 0.7f) * 0.5f);
        // górne i dolne skrzydło jako obrócone elipsy
        float ux = a - 2.05f, uy = y + 1.75f, ur = len((ux * 0.78f - uy * 0.62f) / 2.55f, (ux * 0.62f + uy * 0.78f) / 1.5f);
        float lx = a - 1.55f, ly = y - 1.95f, lr = len((lx * 0.74f + ly * 0.67f) / 1.95f, (-lx * 0.67f + ly * 0.74f) / 1.25f);
        float w = Math.min(ur, lr);
        if (w < 1.04f) {
            boolean top = ur < lr;
            float an = top ? (float) Math.atan2(y + 0.35f, a) : (float) Math.atan2(y - 0.3f, a);
            int k = lerp(0xB6F3FF, 0x1F56FF, clamp(w * 1.15f + 0.12f * (float) Math.sin(t * 2 + a)));
            k = lerp(k, 0x8A2BFF, sm(0.55f, 0.85f, w) * 0.6f);
            k = lerp(k, 0x070818, clamp(sm(0.76f, 0.88f, w) + band((float) Math.sin(an * (top ? 6.5f : 6)), 0.13f) * sm(0.25f, 0.7f, w) * 0.85f));
            if (w > 0.86f && w < 0.96f && fract(an * 4.5f) < 0.42f) k = 0xEAF8FF;
            c = lerp(c, k, aa((w - 1) * 1.6f));
        }
        float body = Math.max(Math.abs(u - 5) - 0.17f * (1 - Math.abs(y) * 0.12f), Math.abs(y - 0.2f) - 2.1f);
        c = lerp(c, 0x0A0A14, aa(body));
        float ant = Math.abs(Math.abs(u - 5) - 0.12f - (float) Math.pow(clamp((-1.8f - y) / 2.3f), 1.6f) * 1.35f);
        if (y < -1.8f && y > -4.1f) c = lerp(c, 0x9CC9FF, band(ant, 0.06f));
        return lerp(c, 0x9CC9FF, aa(len(Math.abs(u - 5) - 1.45f, y + 4.1f) - 0.12f));
    }

    private static final float[] WOLF = {0, 5.4f, 0.8f, 5.1f, 1.7f, 2.7f, 2.8f, 5.6f, 3.5f, 7.7f, 2.9f, 8.7f, 3.1f, 9.6f, 2.1f, 10.2f, 1.4f, 11.6f, 0.75f, 12.7f, 0, 13};

    private static int wolf(float u, float v, float t) {
        int c = lerp(0x0B1230, 0x2C4C86, v / 14);
        float moon = len(u - 5, v - 6.6f);
        c = stars(c, u, v, moon > 4.5f ? 0.02f : 0, t);
        c = lerp(c, 0xBFD6FF, (float) Math.exp(-Math.max(0, moon - 4) * 1.4f) * 0.5f);
        if (moon < 4.1f) c = lerp(c, lerp(0xF3F6FF, 0xBCC9E6, clamp((fbm(u * 0.7f, v * 0.7f) - 0.35f) * 2)), aa(moon - 4));
        float a = Math.abs(u - 5);
        if (v > 12.6f - 1.6f * hash((int) (u * 2.6f), 5) * (1 - Math.abs(fract(u * 2.6f) - 0.5f) * 2)) c = 0x070B1C;
        float d = poly(a, v, WOLF);
        if (d < 0.1f) {
            float fur = noise(a * 5, v * 2.2f);
            int f = lerp(0x5D6E92, 0x26304C, clamp(a / 3.3f + (fur - 0.5f) * 0.8f));
            // jasna maska, ciemne czoło i uszy
            if (a < 1.75f - Math.abs(v - 9.3f) * 0.34f + fur * 0.35f && v > 7.7f) f = lerp(0xDCE5F6, 0x9DACCB, fur);
            if (a < 0.42f + (v - 5) * 0.06f && v < 10.4f) f = lerp(0x323F61, 0x8B9BBE, clamp((v - 7) / 4));
            float ear = poly(a, v, EAR);
            if (ear < 0) f = 0x151B30;
            if (v > 11 && a < 0.62f - (v - 11) * 0.33f && v < 12) f = 0x0B0D18;
            if (v >= 12 && a < 0.06f) f = 0x0B0D18;
            float ex = a - 1.42f, ey = v - 7.95f + ex * 0.45f, eye = len(ex / 0.62f, ey / 0.27f) - 1;
            f = lerp(f, 0x0A0D1A, aa((eye - 0.35f) * 0.5f));
            float g = 0.8f + 0.2f * (float) Math.sin(t * 1.7f);
            f = lerp(f, lerp(0x3AC6FF, 0xE9FCFF, clamp(1 - len(ex / 0.3f, ey / 0.3f))), aa(eye * 0.4f) * g);
            f = lerp(f, 0x59D0FF, clamp((float) Math.exp(-len(ex, ey) * 2.6f)) * 0.35f * g);
            c = lerp(c, f, aa(d));
        }
        return c;
    }

    private static final float[] EAR = {1.25f, 5.1f, 1.75f, 3.6f, 2.35f, 5.4f};

    private static int skull(float u, float v, float t) {
        int c = lerp(0x0D0714, 0x2A0F2E, fbm(u * 0.5f, v * 0.5f));
        float a = Math.abs(u - 5), y = v - 7.2f;
        float fl = noise(u * 1.3f, v * 1.1f + t * 1.9f) * 0.65f + noise(u * 2.8f, v * 2.2f + t * 3) * 0.35f, head = len(a / 3.05f, y / 3.1f);
        // zielono-fioletowy płomień wokół czaszki
        float fire = clamp((1.75f - head) * 1.25f - (1 - fl) * 0.95f + (y < 0 ? 0.25f : -0.1f * y));
        c = lerp(c, 0x5B1FBF, clamp(fire * 1.6f));
        c = lerp(c, 0x35F0A0, sm(0.35f, 0.9f, fire));
        float jaw = Math.max(a - (2.05f - Math.max(0, y - 2.4f) * 0.42f), Math.max(1.4f - y, y - 4.6f));
        float d = Math.min((len(a / 2.75f, y / 2.65f) - 1) * 2.6f, jaw);
        if (d < 0.1f) {
            int b = lerp(0xF3EBDD, 0xA391A0, clamp((a - 1) * 0.28f + (y + 1) * 0.1f + noise(u * 2, v * 2) * 0.25f));
            float eye = len((a - 1.15f) / 0.84f, (y - 0.45f) / 0.76f) - 1;
            b = lerp(b, 0x120818, aa(eye * 0.8f));
            if (eye < 0.1f) b = lerp(b, 0x4CFFB4, clamp((float) Math.exp(-len(a - 1.1f, y - 0.5f) * 3.6f) * (1.2f + 0.3f * (float) Math.sin(t * 3))));
            if (y > 1.35f && y < 2.15f && a < (y - 1.3f) * 0.5f && a > 0.05f) b = 0x120818;
            // zęby
            if (y > 2.75f && y < 3.75f && a < 1.6f) b = Math.abs(y - 3.25f) < 0.06f || fract(a * 1.9f + 0.5f) < 0.13f ? 0x2B1830 : 0xF7F1E4;
            float crack = Math.abs(u - 6.2f - 0.25f * (float) Math.sin(v * 5));
            if (v < 6.4f && crack < 0.05f) b = 0x5B4757;
            c = lerp(c, b, aa(d));
        }
        return c;
    }

    private static int spider(float u, float v) {
        int c = lerp(0x16161D, 0x2E0A12, v / 16);
        // pajęczyna z lewego górnego rogu
        float r = len(u + 0.4f, v + 0.4f), an = (float) Math.atan2(v + 0.4f, u + 0.4f), seg = an / 0.2244f, f = fract(seg), sag = 1 - 0.14f * 4 * f * (1 - f);
        float ring = r / sag * 0.72f, web = Math.max(band((f < 0.5f ? f : 1 - f) * 0.2244f * r, 0.045f), band(Math.abs(fract(ring) - 0.5f) - 0.5f, 0.05f));
        if (r < 15) c = lerp(c, 0xC9CBD8, web * clamp(1.15f - r / 15) * 0.9f);
        // pająk na nitce
        float sx = u - 6.5f, sy = v - 10.6f, a = Math.abs(sx);
        if (v < 9.4f) c = lerp(c, 0xE6E7F0, band(sx, 0.035f) * 0.9f);
        float leg = 9;
        for (int i = 0; i < 4; i++) {
            float kx = 1.05f + (i == 0 || i == 3 ? 0.05f : 0.35f), ky = -1.35f + i * 0.72f, ex = kx + 0.55f, ey = ky + (i < 2 ? -0.75f : 1);
            leg = Math.min(leg, Math.min(seg(a, sy, 0.2f, -0.35f + i * 0.16f, kx, ky), seg(a, sy, kx, ky, ex, ey)));
        }
        c = lerp(c, 0x050507, aa(leg - 0.07f));
        float bd = len(sx / 0.78f, (sy - 0.75f) / 0.98f) - 1, hd = len(sx, sy + 0.42f) - 0.45f;
        c = lerp(c, lerp(0x23232D, 0x050507, clamp(len(sx + 0.25f, sy - 0.4f))), aa(Math.min(bd * 0.8f, hd)));
        float hour = Math.abs(sy - 0.8f);
        if (hour < 0.42f && a < 0.07f + hour * 0.62f) c = 0xE3142E;
        return lerp(c, 0xFF3B4E, aa(len(a - 0.15f, sy + 0.6f) - 0.07f));
    }

    private static int snake(float u, float v) {
        int c = lerp(0x101612, 0x1D2B1E, noise(u * 1.4f, v * 1.4f));
        float gold = 0;
        c = lerp(c, 0x2C4030, band((float) Math.sin(u * 2.2f) * (float) Math.sin(v * 2.2f), 0.06f) * 0.6f);
        // ciało wije się od ogona (dół) do głowy (góra)
        if (v > 3.4f && v < 15) {
            float k = (v - 3.4f) * 0.93f, mx = 5 + 2.35f * (float) Math.sin(k), sl = 2.35f * 0.93f * (float) Math.cos(k), d = (u - mx) / (float) Math.sqrt(1 + sl * sl);
            float w = 0.85f * clamp((15 - v) / 5 + 0.12f) * clamp(0.6f + (v - 3.4f) * 0.35f), sh = (u - mx - 0.35f) / (float) Math.sqrt(1 + sl * sl);
            if (Math.abs(sh) < w) c = mul(c, 0.5f);
            if (Math.abs(d) < w) {
                float f = d / w, along = k * 2.9f + (float) Math.sin(k * 2) * 0.35f;
                float dia = Math.abs(fract(along * 0.55f) - 0.5f) * 2 + Math.abs(f) * 0.95f;
                int s = dia < 0.62f ? 0xF2C04A : dia < 0.86f ? 0x11130D : 0x3FA45A;
                float sc = (float) (Math.sin(along * 9 + f * 5) * Math.sin(along * 9 - f * 5));
                s = mul(s, (0.88f + 0.16f * sc) * (1.12f - 0.75f * f * f) * (f < 0 ? 1.08f : 0.95f));
                c = s;
            }
        }
        float hx = u - 5, hy = v - 3, h = len(hx / 0.92f, hy / 1.15f) - 1;
        if (v < 1.95f && v > 0.7f) {
            float fork = v < 1.25f ? Math.abs(Math.abs(hx) - (1.25f - v) * 0.7f) : Math.abs(hx);
            if (fork < 0.1f) c = 0xFF3B4E;
        }
        c = lerp(c, lerp(0x54BE70, 0x1D5A33, clamp(len(hx + 0.2f, hy + 0.4f) * 0.8f)), aa(h * 0.8f));
        float eye = len(Math.abs(hx) - 0.5f, hy + 0.25f);
        c = lerp(c, 0xFFDF4A, aa(eye - 0.21f));
        return Math.abs(Math.abs(hx) - 0.5f) < 0.05f && Math.abs(hy + 0.25f) < 0.19f ? 0x0A0A06 : c;
    }

    private static int cat(float u, float v, float t) {
        int c = lerp(0x2A1450, 0xE06AA6, clamp(v / 15));
        float moon = len(u - 5, v - 6);
        c = stars(c, u, v, v < 9 && moon > 4 ? 0.014f : 0, t);
        c = lerp(c, 0xFFE9C4, (float) Math.exp(-Math.max(0, moon - 3.7f) * 1.3f) * 0.45f);
        c = lerp(c, 0xFFF4DA, aa(moon - 3.7f));
        // siedzący kot z ogonem
        float a = Math.abs(u - 5), body = len((u - 5) / 2.05f, (v - 11.6f) / 3) - 1, head = len(a / 1.55f, (v - 7.6f) / 1.3f) - 1;
        float ear = poly(a, v, CAT_EAR), sw = 0.5f * (float) Math.sin(t * 1.4f);
        float tail = 9;
        if (u > 5) {
            float an = (float) Math.atan2(v - 11.8f, u - 7.2f - sw * 0.2f), r = len(u - 7.2f - sw * 0.2f, v - 11.8f);
            tail = Math.min(an > -1.9f && an < 1.7f ? Math.abs(r - 1.45f) - 0.27f : 9, len(u - 6.72f - sw * 0.2f, v - 10.42f) - 0.27f);
        }
        float d = Math.min(Math.min(body * 1.8f, head * 1.2f), Math.min(ear, tail));
        if (v > 14.2f) d = Math.min(d, 14.2f - v);
        c = lerp(c, 0x100A1C, aa(d));
        c = lerp(c, 0x3A2A55, band(d + 0.12f, 0.09f) * 0.7f);
        boolean blink = t % 4.3f < 0.14f;
        float ex = a - 0.66f, ey = v - 7.5f, eye = len(ex / 0.42f, ey / (blink ? 0.04f : 0.34f)) - 1;
        c = lerp(c, lerp(0xC8FF4A, 0x58D64A, clamp(ey + 0.5f)), aa(eye * 0.4f));
        if (!blink && Math.abs(ex) < 0.08f && Math.abs(ey) < 0.3f) c = 0x0A0A10;
        if (Math.abs(v - 8.15f) < 0.1f && a < 0.16f - (v - 8.05f) * 0.6f) c = 0xFF8FB4;
        float wh = Math.min(seg(a, v, 0.75f, 8.25f, 2.3f, 8f), seg(a, v, 0.75f, 8.4f, 2.25f, 8.65f));
        return lerp(c, 0xCDBDE6, band(wh, 0.035f) * 0.75f);
    }

    private static final float[] CAT_EAR = {0.35f, 6.7f, 1.25f, 5.1f, 1.6f, 7.4f};

    private static int ghost(float u, float v, float t) {
        int c = lerp(0x131A3C, 0x3E2A66, fbm(u * 0.4f + t * 0.05f, v * 0.4f) * 1.4f);
        c = stars(c, u, v, 0.012f, t);
        for (int i = 0; i < 3; i++) {
            float s = i == 0 ? 1 : 0.42f, gx = (u - (i == 0 ? 5 : i == 1 ? 1.8f : 8.2f)) / s, gy = (v - (i == 0 ? 7.4f : i == 1 ? 13 : 2.6f) - 0.35f * (float) Math.sin(t * 1.5f + i * 2)) / s, a = Math.abs(gx);
            if (a > 4.4f || gy < -5 || gy > 5.4f) continue;
            float wave = 3.3f + 0.45f * (float) Math.sin(gx * 3.4f + t * 3), d = gy < -0.6f ? len(gx, gy + 0.6f) - 2.5f : Math.max(a - 2.5f - (gy + 0.6f) * 0.05f, gy - wave);
            float arm = seg(a, gy, 2.2f, 0.6f, 3.2f, -0.25f + 0.2f * (float) Math.sin(t * 2.4f)) - 0.42f;
            d = Math.min(d, arm);
            c = lerp(c, 0x9FC2FF, (float) Math.exp(-Math.max(0, d) * 1.5f) * 0.4f);
            int g = lerp(0xFFFFFF, 0xA9BEF2, clamp((gy + 2) / 6 + a * 0.08f));
            if (len(a - 0.85f, (gy + 0.75f) * 0.8f) < 0.38f) g = len(a - 0.75f, gy + 0.95f) < 0.13f ? 0xFFFFFF : 0x1B1D3A;
            if (len(gx / 0.36f, (gy - 0.25f) / 0.42f) < 1) g = 0x1B1D3A;
            if (len(a - 1.5f, (gy + 0.05f) * 1.5f) < 0.32f) g = 0xFFA6C4;
            c = lerp(c, g, aa(d * s) * 0.96f);
        }
        return c;
    }

    private static int jellyfish(float u, float v, float t) {
        int c = lerp(0x0A3A78, 0x030A26, v / 14);
        c = lerp(c, 0x58B8FF, clamp(band(u - 3 - v * 0.18f, 0.9f) + band(u - 7.5f + v * 0.1f, 0.6f)) * 0.16f * clamp(1 - v / 12));
        for (int i = 0; i < 3; i++) {
            float s = i == 0 ? 1 : i == 1 ? 0.5f : 0.36f, jx = (u - (i == 0 ? 4.7f : i == 1 ? 8.1f : 1.6f)) / s, jy = (v - (i == 0 ? 6 : i == 1 ? 2.6f : 12.2f) - 0.3f * (float) Math.sin(t * 0.9f + i * 2)) / s;
            float pulse = 1 + 0.07f * (float) Math.sin(t * 2 + i), a = Math.abs(jx) / pulse;
            int glow = i == 1 ? 0x7DF3FF : i == 2 ? 0xC79BFF : 0xFF7BD5;
            float r = len(a / 2.6f, jy / 2.5f);
            c = lerp(c, glow, (float) Math.exp(-Math.max(0, r - 0.8f) * 2) * 0.3f);
            // macki
            if (jy > 0 && jy < 8.5f && a < 2.6f) {
                float fade = 1 - jy / 8.5f;
                for (int k = 0; k < 6; k++) {
                    float x = -2 + k * 0.8f + 0.35f * (float) Math.sin(jy * 1.1f - t * 2.1f + k) * Math.min(1, jy * 0.4f);
                    c = lerp(c, lerp(glow, 0xFFFFFF, 0.35f), band(jx - x * pulse, k % 2 == 0 ? 0.05f : 0.13f) * fade * (k % 2 == 0 ? 0.9f : 0.5f));
                }
            }
            float rim = 0.25f + 0.2f * (float) Math.sin(jx * 4.5f);
            if (r < 1 && jy < rim) {
                float lines = band((float) Math.sin(jx * 2.6f / Math.max(0.25f, (float) Math.sqrt(Math.max(0, 1 - jy * jy / 6.25f)))), 0.16f);
                int b = lerp(glow, 0xFFFFFF, clamp(0.12f + sm(0.75f, 1, r) * 0.65f + lines * 0.3f));
                c = lerp(c, b, 0.5f + 0.42f * sm(0.4f, 1, r));
                c = lerp(c, 0xFFFFFF, aa(len((jx + 1) / 0.7f, (jy + 1.5f) / 0.3f) - 1) * 0.7f);
            }
        }
        for (int i = 0; i < 9; i++) {
            float by = 16.5f - fract(t * 0.05f * (1 + hash(i, 111)) + hash(i, 112)) * 18, bx = hash(i, 113) * 10 + 0.2f * (float) Math.sin(t * 2 + i), r = len(u - bx, v - by);
            c = lerp(c, 0xCFEFFF, band(r - 0.16f, 0.045f) * 0.75f);
        }
        return c;
    }

    private static int bats(float u, float v, float t) {
        int c = lerp(0x3A0A14, 0xFF7A2E, clamp(v / 14));
        float moon = len(u - 5.2f, v - 6);
        c = lerp(c, 0xFFE0A0, (float) Math.exp(-Math.max(0, moon - 3) * 0.9f) * 0.55f);
        if (moon < 3.1f) c = lerp(c, lerp(0xFFF2C8, 0xF0B866, clamp((fbm(u * 0.8f + 3, v * 0.8f) - 0.38f) * 2.4f)), aa(moon - 3));
        for (int i = 0; i < 8; i++) {
            float s = 0.4f + hash(i, 121) * 0.55f, bx = 1.6f + (i * 3 % 8) * 0.95f + 0.6f * (float) Math.sin(t * 0.7f + i * 2), by = 1.7f + i * 1.02f + 0.45f * (float) Math.sin(t * 1.1f + i);
            float dx = Math.abs(u - bx) / s, dy = (v - by) / s, fl = 0.35f * (float) Math.sin(t * 8 + i * 1.7f);
            if (dx > 1.8f || Math.abs(dy) > 1.4f) continue;
            // skrzydło: łuk u góry, trzy ząbki u dołu
            float top = -0.38f + 0.3f * (float) Math.sin(dx * 1.9f) * (fl - 0.7f) + dx * 0.12f, bot = 0.28f - dx * 0.1f - 0.22f * Math.abs((float) Math.sin(dx * 3.2f)) + fl * dx * 0.35f;
            if (dx < 1.65f && dy > top && dy < bot || len(dx / 0.22f, dy / 0.4f) < 1 || dx > 0.05f && dx < 0.2f && dy > -0.55f && dy < 0) c = 0x14060C;
        }
        // cmentarne wzgórze i zamek
        float hill = 13 - 0.6f * (float) Math.sin(u * 0.7f), tw = 9;
        for (int i = 0; i < 4; i++) {
            float x = 1.4f + i * 0.95f, h = i == 1 ? 9.2f : i == 2 ? 10.2f : 11, w = 0.38f, a = Math.abs(u - x);
            if (a < w && v > h || a < (v - h + 1.3f) * 0.42f && v > h - 1.3f && v < h) tw = 0;
        }
        if (v > hill || tw == 0) c = 0x14060C;
        for (int i = 0; i < 3; i++) if (Math.abs(u - 2.35f - (i - 1) * 0.95f) < 0.1f && Math.abs(v - 11.6f + (i == 1 ? 0.9f : 0)) < 0.2f) c = 0xFFC44D;
        return c;
    }

    // ── znaki ──

    /** Tło pod emblemat: głęboki kolor z delikatną tkaniną i winietą. */
    private static int cloth(float u, float v, int a, int b) {
        int c = lerp(a, b, clamp(len(u - 5, (v - 7.5f) * 0.7f) / 6.8f));
        return mul(c, 0.96f + 0.05f * (float) Math.sin(u * 25) * (float) Math.sin(v * 25));
    }

    /** Podwójna ramka przy brzegu. */
    private static int trim(int c, float u, float v, int col) {
        float e = Math.min(Math.min(u, 10 - u), Math.min(v, 16 - v));
        return e > 0.45f && e < 0.65f || e > 0.82f && e < 0.9f ? lerp(c, col, 0.9f) : c;
    }

    private static int gold(float f) {
        f = clamp(f);
        return f < 0.5f ? lerp(0x8A5A14, 0xE9B23A, f * 2) : lerp(0xE9B23A, 0xFFF4C2, f * 2 - 1);
    }

    private static final float[] CROWN = {0, 5.2f, 0.75f, 7.6f, 1.95f, 6f, 2.35f, 8.1f, 3.6f, 6.4f, 2.95f, 10.4f, 0, 10.4f};

    private static int crown(float u, float v, float t) {
        int c = trim(cloth(u, v, 0x6A1030, 0x22040F), u, v, 0xD9A23C);
        float a = Math.abs(u - 5), d = poly(a, v, CROWN), sh = band(u + v * 0.5f - fract(t * 0.25f) * 26 + 5, 0.7f);
        c = lerp(c, 0xFFB84A, (float) Math.exp(-Math.max(0, d) * 1.2f) * 0.3f);
        c = lerp(c, lerp(gold(0.85f - (v - 5.4f) * 0.13f + 0.14f * (float) Math.sin(u * 3)), 0xFFFFFF, sh * 0.75f), aa(d));
        if (v > 9.35f && v < 10.4f && a < 3.1f) {
            c = lerp(0xB87B1E, 0xF6CF62, band(v - 9.85f, 0.3f));
            float g = Math.abs(fract(u * 0.8f) - 0.5f) / 0.8f;
            int gem = ((int) Math.floor(u * 0.8f) & 1) == 0 ? 0xE0244A : 0x2A7BFF;
            c = lerp(c, lerp(gem, 0xFFFFFF, clamp(1 - len(g + 0.05f, v - 9.75f) * 5)), aa(len(g, v - 9.87f) - 0.3f));
        }
        for (int i = 0; i < 3; i++) {
            float bx = i == 0 ? 0 : i == 1 ? 1.95f : 3.6f, by = i == 0 ? 4.95f : i == 1 ? 5.75f : 6.15f, r = len(a - bx, v - by);
            c = lerp(c, lerp(0xFFFFFF, 0xE3A93A, clamp(r * 3)), aa(r - 0.34f));
        }
        for (int i = 0; i < 3; i++) c = sparkle(c, u - (i == 0 ? 2.4f : i == 1 ? 7.8f : 5.6f), v - (i == 0 ? 4 : i == 1 ? 4.6f : 12.4f), t + i * 1.3f);
        return c;
    }

    private static int swords(float u, float v, float t) {
        int c = trim(cloth(u, v, 0x243048, 0x090C16), u, v, 0x8FA4C8);
        float glow = len(u - 5, v - 7.6f);
        c = lerp(c, 0x4AA0FF, (float) Math.exp(-glow * 0.75f) * 0.4f);
        for (int i = 0; i < 2; i++) {
            float mx = i == 0 ? u - 5 : 5 - u, my = v - 7.8f, al = mx * 0.62f - my * 0.785f, ac = mx * 0.785f + my * 0.62f, w = Math.abs(ac);
            // cień drugiego miecza
            if (i == 1 && w < 0.62f && al > -4 && al < 5.2f) c = mul(c, 0.72f);
            if (al > -1.9f && al < 5.2f && w < 0.4f * clamp((5.2f - al) * 1.1f)) {
                float sh = band(al - fract(t * 0.4f + i * 0.5f) * 14 + 4, 0.55f);
                c = lerp(ac > 0 ? 0xE9F1FF : 0x9AAFD0, 0xFFFFFF, sh);
                if (w < 0.06f) c = 0x6C82A8;
            }
            if (Math.abs(al + 2.1f) < 0.24f && w < 1.2f) c = gold(0.75f - Math.abs(al + 2.1f) * 2 + 0.1f * w);
            if (al < -2.3f && al > -3.9f && w < 0.2f) c = fract(al * 3) < 0.35f ? 0x2A1712 : 0x6E3A24;
            float p = len(al + 4.1f, ac);
            c = lerp(c, gold(1 - p * 1.4f), aa(p - 0.36f));
        }
        return sparkle(c, u - 5, v - 7.7f, t);
    }

    private static final float[] SHIELD = {0, 3, 3.3f, 3.7f, 3.3f, 8, 2.5f, 10.6f, 0, 13};

    private static int shield(float u, float v) {
        int c = cloth(u, v, 0x1C3A2E, 0x07130F);
        float a = Math.abs(u - 5), d = poly(a, v, SHIELD);
        c = lerp(c, 0x000000, (float) Math.exp(-Math.max(0, d - 0.1f) * 2.2f) * 0.5f);
        if (d < 0.1f) {
            boolean q = u < 5 ^ v < 7.6f;
            int f = q ? lerp(0x1F7D58, 0x0E4A35, v / 14) : lerp(0xF1ECDD, 0xB9B3A2, v / 14);
            f = mul(f, 1.08f - 0.18f * a / 3.3f);
            // krzyż i lilie w polach
            if (a < 0.32f || Math.abs(v - 7.6f) < 0.32f) f = gold(0.72f - Math.min(a, Math.abs(v - 7.6f)) * 1.4f);
            float fx = Math.abs(a - 1.75f), fy = v < 7.6f ? v - 5.6f : v - 9.6f;
            float lil = Math.min(len(fx / 0.24f, fy / 0.85f) - 1, Math.min((Math.abs(len(fx - 0.45f, (fy + 0.05f)) - 0.32f) - 0.1f) * 3 + (fy > 0.25f ? 3 : 0), Math.max(Math.abs(fy - 0.28f) - 0.09f, fx - 0.45f) * 3));
            f = lerp(f, q ? 0xF6D479 : 0x15543C, aa(lil * 0.3f));
            if (d > -0.38f) f = gold(0.45f + (d + 0.19f) * 1.6f * (v < 8 ? -1 : 1) + 0.25f);
            c = lerp(c, f, aa(d));
        }
        return c;
    }

    private static int yinyang(float u, float v, float t) {
        int c = lerp(0x20242E, 0x0B0D13, fbm(u * 0.5f, v * 0.5f));
        float cx = u - 5, cy = v - 7.8f, r = len(cx, cy), a = t * 0.4f, x = cx * (float) Math.cos(a) + cy * (float) Math.sin(a), y = -cx * (float) Math.sin(a) + cy * (float) Math.cos(a);
        // pociągnięcia pędzla wokół
        float an = (float) Math.atan2(cy, cx), br = r - 4.15f - 0.25f * noise(an * 3 + 9, 2);
        c = lerp(c, 0xE8E4DA, band(br, 0.16f + 0.12f * noise(an * 6 + 20, 4)) * (0.3f + 0.7f * noise(an * 14 + 40, r * 3)));
        if (r < 3.5f) {
            boolean w = x > 0;
            float h1 = len(x, y + 1.7f), h2 = len(x, y - 1.7f);
            if (h1 < 1.7f) w = true;
            if (h2 < 1.7f) w = false;
            if (h1 < 0.5f) w = false;
            if (h2 < 0.5f) w = true;
            c = lerp(c, w ? lerp(0xFFFFFF, 0xD5D9E6, r / 4) : lerp(0x05060A, 0x1C2030, r / 4), aa(r - 3.4f));
        }
        return c;
    }

    private static final float[] BOLT = {5.9f, 2.2f, 2.7f, 8.4f, 4.7f, 8.4f, 3.7f, 14, 7.6f, 6.9f, 5.4f, 6.9f, 7.2f, 2.2f};

    private static int bolt(float u, float v, float t) {
        float zap = Math.max(0, (float) Math.sin(t * 2.3f)) * (hash((int) (t * 14), 3) > 0.45f ? 1 : 0.6f);
        int c = lerp(0x0B1024, 0x23307A, fbm(u * 0.5f + t * 0.1f, v * 0.5f) * 1.3f);
        float d = poly(u, v, BOLT);
        c = lerp(c, 0xFFD32E, (float) Math.exp(-Math.max(0, d) * (1.5f - zap * 0.4f)) * 0.7f);
        // drobne wyładowania
        for (int i = 0; i < 4; i++) {
            float ph = (float) Math.floor(t * 5 + i * 0.4f), y0 = 3 + hash((int) ph, i) * 9, dir = i % 2 == 0 ? 1 : -1, dx = (u - 5) * dir;
            if (dx < 1 || dx > 4.6f) continue;
            float y = y0 + (noise(dx * 2.2f + ph * 7, i * 3) - 0.5f) * 2.4f;
            c = lerp(c, 0xCFE2FF, band(v - y, 0.06f) * (1 - (dx - 1) / 3.6f));
        }
        return lerp(lerp(c, 0x5A2E00, aa(d - 0.16f)), lerp(0xFFF7C4, 0xFFB31A, clamp((v - 2) / 12)), aa(d));
    }

    /** Odległość (przybliżona) od serca o środku w (0, 0), szerokość ~2. */
    private static float heartD(float x, float y) {
        x = Math.abs(x);
        y = -y;
        if (y + x > 1) return len(x - 0.25f, y - 0.75f) - 0.3535f;
        float k = Math.max(x + y, 0) * 0.5f;
        return Math.min(len(x, y - 1), len(x - k, y - k)) * Math.signum(x - y);
    }

    private static int heart(float u, float v, float t) {
        float beat = 1 + 0.06f * (float) Math.exp(-fract(t * 1.1f) * 5) + 0.035f * (float) Math.exp(-fract(t * 1.1f - 0.22f) * 7);
        int c = cloth(u, v, 0x4A0D2C, 0x14030D);
        for (int i = 0; i < 9; i++) {
            float p = fract(t * 0.07f * (1 + hash(i, 131)) + hash(i, 132)), s = 0.35f + hash(i, 133) * 0.4f, d = heartD((u - hash(i, 134) * 10) / s, (v - 17 + p * 19) / s - 0.5f) * s;
            c = lerp(c, 0xFF6C9C, aa(d) * 0.4f * (1 - p));
        }
        float S = 5.4f * beat, d = heartD((u - 5) / S, (v - 10.6f) / S) * S;
        c = lerp(c, 0xFF2E63, (float) Math.exp(-Math.max(0, d) * 0.95f) * 0.55f);
        if (d < 0.1f) {
            int h = lerp(0xFF7A9E, 0xB3083A, clamp((v - 4.8f) / 6.5f + (u - 5) * 0.06f));
            h = lerp(h, 0x7A0428, sm(-0.55f, 0, d) * 0.6f);
            h = lerp(h, 0xFFFFFF, aa(len((u - 3.35f) * 0.85f + (v - 6.3f) * 0.6f, ((v - 6.3f) * 0.85f - (u - 3.35f) * 0.6f) * 1.9f) - 0.62f) * 0.75f);
            c = lerp(c, h, aa(d));
        }
        return c;
    }

    private static int rose(float u, float v) {
        int c = trim(cloth(u, v, 0x1E1B26, 0x0A090E), u, v, 0x9B2338);
        // łodyga i liście
        float st = Math.abs(u - 5 - 0.35f * (float) Math.sin((v - 8) * 0.7f));
        if (v > 8 && v < 14.4f) c = lerp(c, 0x2F7A45, aa(st - 0.13f));
        for (int i = 0; i < 2; i++) {
            float dir = i == 0 ? 1 : -1, lx = (u - 5) * dir - 1.25f, ly = v - 11.1f - i * 1.1f, al = lx * 0.85f - ly * 0.53f, ac = lx * 0.53f + ly * 0.85f, lf = Math.abs(ac) - 0.55f * (1 - al * al / 1.5f);
            if (Math.abs(al) < 1.25f) c = lerp(c, lerp(0x47A35C, 0x1B5A33, clamp(ac + 0.5f + band((float) Math.sin((al + Math.abs(ac)) * 9), 0.2f) * 0.3f)), aa(lf));
        }
        // kwiat: spirala płatków
        float cx = u - 5, cy = v - 5.9f, r = len(cx, cy * 1.06f), an = (float) Math.atan2(cy, cx), R = 3 + 0.22f * (float) Math.sin(an * 5 + 0.7f);
        if (r < R + 0.1f) {
            float s = fract((float) Math.log(r + 0.32f) * 2.05f - an * 0.4775f * 2 / 3f * 1.0f), sh = 0.25f + 0.75f * s;
            int p = lerp(0x5E0618, 0xF0304E, sh);
            p = lerp(p, 0xFF9AA8, sm(0.86f, 1, s) * 0.75f);
            p = mul(p, 0.72f + 0.35f * clamp(r / R) + 0.08f * (float) Math.sin(an * 5 + r * 3));
            c = lerp(c, p, aa(r - R));
        }
        return c;
    }

    private static int diamond(float u, float v, float t) {
        int c = lerp(0x061626, 0x0F4A6B, fbm(u * 0.4f, v * 0.4f) * 1.3f);
        float a = Math.abs(u - 5), d = poly(a, v, DIAMOND);
        c = lerp(c, 0x5FE7FF, (float) Math.exp(-Math.max(0, d) * 0.9f) * 0.4f);
        if (d < 0.1f) {
            // fasetki: korona nad rondystą i zbiegające się ściany pod nią
            int f;
            if (v < 6.9f) {
                float k = (v - 4.6f) / 2.3f, z = a - k * 0.55f;
                f = z < 1.1f - k * 0.45f ? 0xE9FDFF : z < 2 ? 0x8DEBFF : 0x46BFE6;
                if (a < 1.75f - k * 1.4f + 0.2f) f = 0xFFFFFF;
            } else {
                float w = a / Math.max(0.05f, 3.95f * (1 - (v - 6.9f) / 6.2f));
                f = w < 0.34f ? 0xC7F7FF : w < 0.7f ? 0x5AD2F2 : 0x2596C7;
                if (u < 5) f = lerp(f, 0xFFFFFF, 0.22f);
            }
            float shim = noise(u * 0.9f + t * 0.8f, v * 0.9f - t * 0.6f);
            f = lerp(f, 0xFFFFFF, sm(0.6f, 0.85f, shim) * 0.8f);
            f = lerp(f, 0xD6A8FF, sm(0.62f, 0.8f, noise(u * 0.8f - t * 0.5f + 30, v * 0.8f)) * 0.45f);
            if (Math.abs(v - 6.9f) < 0.05f) f = 0xFFFFFF;
            c = lerp(c, f, aa(d));
        }
        c = sparkle(c, u - 2.4f, v - 5, t);
        c = sparkle(c, u - 7.7f, v - 9.6f, t + 1.1f);
        return sparkle(c, u - 6.6f, v - 3.2f, t + 2.2f);
    }

    private static final float[] DIAMOND = {0, 4.6f, 2.4f, 4.6f, 3.95f, 6.9f, 0, 13.1f};

    private static int star(float u, float v, float t) {
        float cx = u - 5, cy = v - 7.6f, r = len(cx, cy), an = (float) Math.atan2(cx, -cy);
        int c = lerp(0x2B1A6B, 0x0A0620, r / 9);
        // wirujące promienie
        c = lerp(c, 0x6B4BE0, clamp(sm(-0.1f, 0.6f, (float) Math.sin(an * 8 + t * 0.6f)) * (1.1f - r / 9)) * 0.6f);
        float d = starD(cx, cy, 3.9f, 1.75f, 5, 0);
        c = lerp(c, 0xFFC93C, (float) Math.exp(-Math.max(0, d) * 1.1f) * 0.6f);
        if (d < 0.1f) {
            float sec = an / 1.2566f, f = fract(sec + 0.5f) - 0.5f;
            int s = lerp(f > 0 ? 0xFFB01F : 0xFFE680, 0xFFFFFF, band(u + v * 0.6f - fract(t * 0.3f) * 24 + 4, 0.6f) * 0.8f);
            c = lerp(c, s, aa(d));
        }
        return stars(c, u, v, r > 4.6f ? 0.012f : 0, t);
    }

    private static int spade(float u, float v) {
        float e = Math.min(Math.min(u, 10 - u), Math.min(v, 16 - v));
        int c = lerp(0x17181D, 0x0A0A0D, v / 16);
        float dg = (float) (Math.sin((u + v) * 2.4f) * Math.sin((u - v) * 2.4f));
        c = lerp(c, 0x24262E, band(dg, 0.1f) * 0.9f);
        if (e > 0.5f && e < 0.66f) c = gold(0.6f + 0.3f * (float) Math.sin(u + v));
        float y = v - 7.9f, S = 4.6f, d = heartD((u - 5) / S, -(y - 0.2f - S * 0.42f + S * 0.0f) / S + 0.42f - 0.42f) * S;
        // pik = odwrócone serce i nóżka
        float hd = heartD((u - 5) / S, (4.9f - v) / S + 0f) * S;
        d = hd;
        float stem = Math.max(Math.abs(u - 5) - 0.18f - Math.max(0, v - 8.8f) * Math.max(0, v - 8.8f) * 0.11f, Math.max(8.4f - v, v - 11.6f));
        d = Math.min(d, stem);
        int g = gold(0.75f - (v - 4.5f) * 0.07f + 0.12f * (float) Math.sin((u - v) * 1.4f));
        c = lerp(c, 0xE9B23A, (float) Math.exp(-Math.max(0, d) * 1.4f) * 0.22f);
        c = lerp(c, d > -0.28f ? g : lerp(0x0D0D11, 0x2B2C35, clamp((u - 2) / 7)), aa(d));
        float mini = Math.min(heartD((u - 1.55f) / 0.8f, (1.35f - v) / 0.8f), heartD((8.45f - u) / 0.8f, (v - 14.65f) / 0.8f)) * 0.8f;
        return lerp(c, g, aa(mini));
    }

    private static int compass(float u, float v, float t) {
        int c = lerp(0xE9D3A2, 0xB98F56, clamp(fbm(u * 0.6f, v * 0.6f) * 1.1f + len(u - 5, (v - 8) * 0.6f) * 0.06f));
        // stara mapa: linie brzegów i siatka
        c = lerp(c, 0x7A5630, band(fbm(u * 0.45f + 5, v * 0.45f) - 0.5f, 0.012f) * 0.8f);
        c = lerp(c, 0x9C7747, Math.max(band(fract(u * 0.5f) - 0.5f, 0.02f), band(fract(v * 0.5f) - 0.5f, 0.02f)) * 0.35f);
        float cx = u - 5, cy = v - 7.6f, r = len(cx, cy), sw = 0.16f * (float) Math.sin(t * 1.1f) + 0.06f * (float) Math.sin(t * 2.7f);
        c = lerp(c, 0x4A2E18, clamp(band(r - 3.9f, 0.07f) + band(r - 3.55f, 0.035f)));
        float an = (float) Math.atan2(cy, cx);
        if (r > 3.55f && r < 3.9f && fract(an * 5.7296f) < 0.5f) c = lerp(c, 0x4A2E18, 0.8f);
        float d2 = starD(cx, cy, 2.5f, 0.75f, 4, 0.7854f), d1 = starD(cx, cy, 3.35f, 0.8f, 4, 0);
        c = lerp(c, fract((an + 0.7854f) / 1.5708f) < 0.5f ? 0x8C5A2B : 0xF3E4BF, aa(d2));
        c = lerp(c, fract(an / 1.5708f) < 0.5f ? 0x4A2E18 : 0xFFF3D2, aa(d1));
        // igła
        float x = cx * (float) Math.cos(sw + 0.5f) + cy * (float) Math.sin(sw + 0.5f), y = -cx * (float) Math.sin(sw + 0.5f) + cy * (float) Math.cos(sw + 0.5f);
        c = lerp(c, y < 0 ? 0xD62828 : 0x2B3A55, aa(Math.abs(x) - 0.3f * (1 - Math.abs(y) / 3.1f)) * (Math.abs(y) < 3.1f ? 1 : 0));
        return lerp(c, gold(1 - r * 2), aa(r - 0.36f));
    }

    private static int royal(float u, float v) {
        int c = cloth(u, v, 0x3B1A86, 0x160838);
        // gronostajowy kołnierz
        if (v < 3.4f + 0.35f * (float) Math.sin(u * 2.2f)) {
            c = lerp(0xFFFFFF, 0xD9D4E4, noise(u * 6, v * 6));
            float gx = u * 0.8f + ((int) Math.floor(v * 0.9f) & 1) * 0.5f, dx = Math.abs(fract(gx) - 0.5f), dy = fract(v * 0.9f) - 0.35f;
            if (dy > 0 && dy < 0.42f && dx < 0.05f + dy * 0.16f) c = 0x17131F;
            return c;
        }
        float gx = u / 2.5f + ((int) Math.floor(v / 2.6f) & 1) * 0.5f, x = Math.abs(fract(gx) - 0.5f) * 2.5f, y = (fract(v / 2.6f) - 0.5f) * 2.6f;
        // złote lilie
        float mid = len(x / 0.2f, (y + 0.1f) / 0.75f) - 1, side = (Math.abs(len(x - 0.4f, y + 0.12f) - 0.3f) - 0.09f) * 3 + (y > 0.12f ? 4 : 0), bar = Math.max(Math.abs(y - 0.24f) - 0.08f, x - 0.4f) * 4, foot = (Math.abs(len(x - 0.36f, y - 0.62f) - 0.2f) - 0.08f) * 4 + (y > 0.66f ? 4 : 0);
        return lerp(c, gold(0.7f - y * 0.35f), aa(Math.min(Math.min(mid, side), Math.min(bar, foot)) * 0.25f));
    }

    // ── magia ──

    /** Znak runiczny z kresek na siatce 2×3, zależny od ziarna. */
    private static float rune(float x, float y, int s) {
        float d = seg(x, y, 0, -1, 0, 1);
        int k = (int) (hash(s, 7) * 6);
        d = Math.min(d, switch (k) {
            case 0 -> Math.min(seg(x, y, 0, -1, 0.65f, -0.4f), seg(x, y, 0.65f, -0.4f, 0, 0.2f));
            case 1 -> Math.min(seg(x, y, 0, -0.9f, 0.6f, -0.4f), seg(x, y, 0, -0.3f, 0.6f, 0.2f));
            case 2 -> Math.min(seg(x, y, 0, 0, 0.6f, -0.9f), seg(x, y, 0, 0, 0.6f, 0.9f));
            case 3 -> Math.min(seg(x, y, -0.55f, -0.8f, 0, -0.2f), seg(x, y, 0.55f, -0.8f, 0, -0.2f));
            case 4 -> Math.min(seg(x, y, -0.6f, -0.5f, 0.6f, 0.5f), seg(x, y, 0.6f, -0.5f, 0.6f, 0.5f));
            default -> Math.min(seg(x, y, 0, -1, 0.6f, -0.2f), Math.min(seg(x, y, 0.6f, -0.2f, 0, 0.1f), seg(x, y, 0, 0.1f, 0.6f, 1)));
        });
        return d;
    }

    private static int runes(float u, float v, float t) {
        float n = noise(u * 1.6f, v * 1.6f) * 0.5f + noise(u * 4, v * 4) * 0.5f;
        int c = lerp(0x15181D, 0x3A4048, n);
        c = lerp(c, 0x0B0D10, band(fbm(u * 0.7f, v * 0.7f) - 0.5f, 0.015f));
        int ix = (int) Math.floor(u / 2.5f), iy = (int) Math.floor((v - 0.6f) / 2.96f);
        if (iy < 0 || iy > 4) return c;
        float x = u - ix * 2.5f - 1.15f, y = v - 0.6f - iy * 2.96f - 1.48f, d = rune(x, y, ix * 7 + iy * 31 + 3);
        float w = clamp(0.5f + 0.9f * (float) Math.sin(t * 1.3f - iy * 0.9f - ix * 0.5f));
        c = lerp(c, 0x05070A, aa(d - 0.17f) * 0.8f);
        c = lerp(c, 0x1E9BFF, (float) Math.exp(-d * 2.8f) * 0.8f * w);
        return lerp(c, 0xD8F4FF, aa(d - 0.08f) * (0.2f + 0.8f * w));
    }

    private static int portal(float u, float v, float t) {
        float cx = u - 5, cy = (v - 8) * 0.72f, r = len(cx, cy), an = (float) Math.atan2(cy, cx);
        float tw = 3.4f / (r + 0.9f) + t * 0.5f, sx = cx * (float) Math.cos(tw) - cy * (float) Math.sin(tw), sy = cx * (float) Math.sin(tw) + cy * (float) Math.cos(tw);
        float n = noise(sx * 0.9f + 9, sy * 0.9f - t * 0.4f) * 0.6f + noise(sx * 2 + 30, sy * 2 + t * 0.5f) * 0.4f;
        int c = lerp(0x180532, 0x7A1FE0, clamp(n * 1.35f));
        c = lerp(c, 0xE58CFF, sm(0.55f, 0.85f, n));
        c = lerp(c, 0x08010F, (float) Math.exp(-r * 1.1f) * 0.85f);
        // obsydianowa rama
        float fr = r - 4.35f + 0.13f * (float) Math.sin(an * 7) + 0.09f * (float) Math.sin(an * 11 + 2);
        c = lerp(c, 0xF3C2FF, band(fr, 0.16f) * 0.85f);
        return lerp(c, lerp(0x0B0814, 0x2A1C44, noise(u * 3, v * 3)), aa(-fr + 0.08f));
    }

    private static int circle(float u, float v, float t) {
        int c = lerp(0x12030A, 0x3A0716, fbm(u * 0.5f, v * 0.5f) * 1.3f);
        float cx = u - 5, cy = v - 8, r = len(cx, cy), a1 = t * 0.35f, a2 = -t * 0.5f, l = 9;
        for (float R : RINGS) l = Math.min(l, Math.abs(r - R));
        // dwa trójkąty (heksagram) i kwadrat w środku, w przeciwnych kierunkach
        for (int i = 0; i < 6; i++) {
            float p = a1 + i * 1.0472f, q = p + 2.0944f;
            l = Math.min(l, seg(cx, cy, 3.5f * (float) Math.cos(p), 3.5f * (float) Math.sin(p), 3.5f * (float) Math.cos(q), 3.5f * (float) Math.sin(q)));
        }
        for (int i = 0; i < 4; i++) {
            float p = a2 + i * 1.5708f, q = p + 1.5708f;
            l = Math.min(l, seg(cx, cy, 1.6f * (float) Math.cos(p), 1.6f * (float) Math.sin(p), 1.6f * (float) Math.cos(q), 1.6f * (float) Math.sin(q)));
        }
        // runy na obwodzie
        if (r > 3.5f && r < 4.45f) {
            float an = ((float) Math.atan2(cy, cx) - a2 * 0.6f) / 0.5236f, k = (float) Math.floor(an);
            l = Math.min(l, rune((an - k - 0.5f) * 0.5236f * 3.97f / 0.36f, (r - 3.97f) / -0.33f, (int) (k + 24) % 12 + 5) * 0.35f + 0.02f);
        }
        float gl = 0.8f + 0.2f * (float) Math.sin(t * 2);
        c = lerp(c, 0xFF2B4D, (float) Math.exp(-l * 4.5f) * 0.75f * gl);
        c = lerp(c, 0xFFE1D6, aa(l - 0.035f) * gl);
        c = lerp(c, 0xFF6B5A, (float) Math.exp(-r * 1.8f) * 0.8f * gl);
        for (int i = 0; i < 8; i++) {
            float p = fract(t * 0.13f + hash(i, 141)), x = 5 + (hash(i, 142) - 0.5f) * 8, y = 14.5f - p * 13;
            c = lerp(c, 0xFF8A6B, clamp(band(len(u - x, v - y), 0.09f) * (1 - p) * 1.5f));
        }
        return c;
    }

    private static final float[] RINGS = {1.6f, 3.5f, 4.45f};

    private static int crystals(float u, float v, float t) {
        int c = lerp(0x0D0822, 0x2A1658, fbm(u * 0.5f, v * 0.5f) * 1.2f);
        c = lerp(c, 0x9B5CFF, (float) Math.exp(-Math.max(0, 14 - v) * 0.3f) * 0.45f);
        // kryształy wyrastające z dołu, od najdalszych
        for (int i = 0; i < 9; i++) {
            float x0 = 0.6f + (i * 5 % 9) * 1.1f, h = 4.2f + hash(i, 151) * 6.4f - Math.abs(x0 - 5) * 0.45f, tilt = (x0 - 5) * 0.075f, w = 0.55f + hash(i, 152) * 0.45f;
            float y = 16.2f - v, x = u - x0 - y * tilt, wy = y > h - 1.3f ? w * Math.max(0, (h - y) / 1.3f) : w;
            if (y > h || Math.abs(x) > wy) continue;
            int base = i % 3 == 0 ? 0x4EE3FF : i % 3 == 1 ? 0xB06CFF : 0xFF7BE0;
            float f = x / w;
            int k = f < -0.3f ? lerp(base, 0xFFFFFF, 0.5f) : f < 0.35f ? base : mul(base, 0.52f);
            k = mul(k, 0.45f + 0.6f * clamp(y / h));
            k = lerp(k, 0xFFFFFF, clamp(band(Math.abs(x) - wy, 0.06f) * 0.7f + band(f + 0.3f, 0.06f) * 0.35f));
            c = lerp(k, 0xFFFFFF, band(y - fract(t * 0.18f + i * 0.31f) * 18, 0.55f) * 0.6f);
        }
        for (int i = 0; i < 7; i++) c = sparkle(c, u - 0.8f - hash(i, 153) * 8.4f, v - 1 - hash(i, 154) * 9, t * 0.8f + i * 1.7f);
        return c;
    }

    private static int voidrift(float u, float v, float t) {
        int c = lerp(0x0E0E14, 0x23232E, noise(u * 1.5f, v * 1.5f));
        // pęknięcie w poprzek, z którego wylewa się pustka
        float mid = 5 + (fbm(v * 0.55f, 4) - 0.5f) * 5.5f + (noise(v * 2.6f, 9) - 0.5f) * 0.9f, w = 1.05f * (float) Math.sin(clamp((v - 0.8f) / 14.4f) * 3.1416f) * (0.85f + 0.15f * (float) Math.sin(t * 1.4f + v)), d = Math.abs(u - mid) - w;
        for (int i = 0; i < 5; i++) {
            float y0 = 3 + i * 2.5f, dir = i % 2 == 0 ? 1 : -1, x = (u - mid) * dir;
            if (x > 0 && x < 3.4f) d = Math.min(d, Math.abs(v - y0 - (noise(x * 2 + i * 9, 3) - 0.5f) * 2 - x * 0.3f) - 0.12f * (1 - x / 3.4f));
        }
        c = lerp(c, 0x8A2BFF, (float) Math.exp(-Math.max(0, d) * 1.7f) * 0.75f);
        c = lerp(c, 0xF0C8FF, band(d, 0.09f));
        if (d < 0) {
            float n = fbm(u * 0.8f + t * 0.1f, v * 0.8f - t * 0.25f);
            c = lerp(lerp(0x05000E, 0x4A11A0, clamp((n - 0.35f) * 2.2f)), 0xF0C8FF, clamp(1 + d * 9) * 0.8f);
            c = stars(c, u, v, 0.06f, t);
        }
        return c;
    }

    private static int soulfire(float u, float v, float t) {
        float n = noise(u * 0.9f, v * 0.55f + t * 1.7f) * 0.6f + noise(u * 2.1f, v * 1.2f + t * 2.8f) * 0.4f, h = v / 16 + (n - 0.5f) * 0.85f - 0.12f * (float) Math.cos((u - 5) * 0.6f) + 0.05f;
        int c = lerp(0x02090E, 0x063B4E, clamp(h * 1.8f));
        c = lerp(c, 0x12B6D6, sm(0.42f, 0.68f, h));
        c = lerp(c, 0x9BFFF4, sm(0.64f, 0.86f, h));
        c = lerp(c, 0xFFFFFF, sm(0.86f, 1.05f, h));
        return c;
    }

    private static int potion(float u, float v, float t) {
        int c = trim(cloth(u, v, 0x2F2140, 0x0F0916), u, v, 0x8C5FC0);
        float a = Math.abs(u - 5), y = v - 9.2f, r = len(u - 5, y), neck = Math.max(a - 0.72f, Math.max(3.7f - v, v - 7)), d = Math.min(r - 3, neck);
        c = lerp(c, 0xFF4FC4, (float) Math.exp(-Math.max(0, d) * 0.9f) * 0.4f);
        if (d < 0.1f) {
            float lvl = 8.3f + 0.16f * (float) Math.sin(u * 2 + t * 2.2f), n = fbm(u * 0.8f + t * 0.15f, v * 0.8f - t * 0.3f);
            int g = 0x574A70;
            if (v > lvl) {
                g = lerp(lerp(0xFF3FA8, 0x7A2BFF, clamp((v - lvl) / 4.4f)), 0xFFB8F0, sm(0.52f, 0.75f, n) * 0.7f);
                for (int i = 0; i < 7; i++) {
                    float by = 12 - fract(t * 0.3f * (0.6f + hash(i, 161)) + hash(i, 162)) * 3.7f, bx = 5 + (hash(i, 163) - 0.5f) * 3.8f;
                    g = lerp(g, 0xFFE6FA, band(len(u - bx, v - by) - 0.15f, 0.06f) * 0.85f);
                }
                if (v < lvl + 0.14f) g = 0xFFD9F5;
            }
            g = lerp(g, 0xFFFFFF, clamp(band(d, 0.13f) * 0.75f + aa(len((u - 3.4f) * 1.6f, (v - 8.4f) * 0.62f) - 0.5f) * 0.55f));
            c = lerp(c, g, aa(d));
        }
        if (a < 1.05f && v > 3.6f && v < 4.05f) c = 0xCBB9E8;
        if (a < 0.62f - (3.6f - v) * -0.05f && v > 2.5f && v < 3.6f) c = lerp(0xB98552, 0x7A5030, noise(u * 6, v * 6));
        return c;
    }

    private static int ember(float u, float v, float t) {
        int c = lerp(0x0A0607, 0x3A1008, sm(7, 16, v));
        float coal = noise(u * 1.5f, v * 1.5f + 4) * 0.6f + noise(u * 3.6f, v * 3.6f) * 0.4f;
        if (v > 12.6f + noise(u * 1.2f, 2)) {
            c = lerp(0x120808, 0x2C1512, coal);
            float hot = band(coal - 0.5f, 0.07f) * (0.65f + 0.35f * (float) Math.sin(t * 1.7f + u * 1.3f));
            c = lerp(c, 0xFF5A14, clamp(hot * 1.2f));
            c = lerp(c, 0xFFE08A, clamp(hot - 0.6f) * 1.6f);
        }
        for (int i = 0; i < 34; i++) {
            float p = fract(t * (0.05f + hash(i, 171) * 0.08f) + hash(i, 172)), y = 14.5f - p * 15.5f, x = hash(i, 173) * 10 + (0.3f + p) * (float) Math.sin(t * 1.4f * hash(i, 174) + i * 2.3f), dx = u - x, dy = v - y, q = dx * dx + dy * dy;
            if (q > 0.7f) continue;
            float r = (float) Math.sqrt(q), s = 0.06f + hash(i, 175) * 0.09f, on = (1 - p * 0.85f) * (0.75f + 0.25f * (float) Math.sin(t * 9 + i));
            c = lerp(c, 0xFF5A14, (float) Math.exp(-r * 6) * 0.75f * on);
            c = lerp(c, 0xFFE9A6, aa(r - s) * on);
        }
        return c;
    }

    // ── technika ──

    private static int circuit(float u, float v, float t) {
        int c = lerp(0x04140F, 0x0A2E22, noise(u * 0.7f, v * 0.7f));
        // ścieżki na siatce: każda komórka ma jeden z trzech układów
        float g = 0.9f, gx = u / g, gy = v / g;
        int ix = (int) Math.floor(gx), iy = (int) Math.floor(gy);
        float x = gx - ix - 0.5f, y = gy - iy - 0.5f, h = hash(ix, iy + 700), d;
        if (h < 0.4f) d = Math.min(Math.abs(len(x + 0.5f, y + 0.5f) - 0.5f), Math.abs(len(x - 0.5f, y - 0.5f) - 0.5f));
        else if (h < 0.8f) d = Math.min(Math.abs(len(x - 0.5f, y + 0.5f) - 0.5f), Math.abs(len(x + 0.5f, y - 0.5f) - 0.5f));
        else d = Math.min(Math.abs(x), Math.abs(y));
        float pulse = band(fract((u + v * 0.7f) * 0.11f - t * 0.35f + hash(ix / 3, iy / 3) * 0.6f) - 0.5f, 0.11f);
        c = lerp(c, lerp(0x1F8F66, 0x7DFFCF, pulse), aa((d - 0.07f) * g));
        c = lerp(c, 0x3DFFB0, (float) Math.exp(-d * 7) * 0.6f * pulse);
        if (h > 0.8f) c = lerp(c, len(x, y) < 0.12f ? 0x04140F : 0xE2C15A, aa((len(x, y) - 0.24f) * g));
        // układ scalony
        float ax = Math.abs(u - 5), ay = Math.abs(v - 7.8f);
        if (ax < 2.75f && ay < 2.75f && (ax > 2.2f && ay < 2.1f && fract(v * 1.6f) < 0.5f || ay > 2.2f && ax < 2.1f && fract(u * 1.6f) < 0.5f)) c = 0xD9BC5E;
        float chip = Math.max(ax, ay) - 2.3f;
        if (chip < 0) {
            c = lerp(0x1B1F26, 0x0C0E12, (v - 5.5f) / 4.6f);
            if (chip > -0.1f) c = 0x3B424F;
            float m = len(u - 5, v - 7.8f), m2 = len(u - 5.55f, v - 7.45f);
            float gl = 0.75f + 0.25f * (float) Math.sin(t * 2);
            if (m < 1.9f) c = lerp(c, 0x3DFFB0, clamp(aa(Math.max(m - 1.25f, 1.12f - m2)) + (m > 1.25f ? band(m - 1.25f, 0.4f) * 0.25f : 0)) * gl);
        }
        return c;
    }

    private static int hologram(float u, float v, float t) {
        int c = lerp(0x020A18, 0x052A4A, v / 16);
        // obracająca się kula z siatki, na projektorze
        float cx = u - 5, cy = v - 6.6f, r = len(cx, cy), R = 3.4f, fl = hash((int) (t * 11), 9) > 0.1f ? 1 : 0.55f;
        float cone = Math.abs(cx) - (14.2f - v) * 0.42f;
        if (v < 14.2f && v > 6.6f) c = lerp(c, 0x1FA8FF, clamp(0.3f - Math.max(0, cone) * 0.6f) * (v - 6) / 9);
        if (r < R) {
            float z = (float) Math.sqrt(R * R - r * r), lat = cy / R, lon = (float) Math.atan2(cx, z), l2 = (float) Math.atan2(cx, -z);
            float la = (float) Math.asin(clamp(lat * 0.5f + 0.5f) * 2 - 1) * 3.8197f, g1 = band(fract(lon * 1.9099f + t * 0.35f) - 0.5f, 0.05f), g2 = band(fract(l2 * 1.9099f + t * 0.35f) - 0.5f, 0.05f), g3 = band(fract(la) - 0.5f, 0.07f);
            float land = fbm(lon * 1.8f + t * 0.35f * 0.94f + 10, cy * 0.75f);
            c = lerp(c, 0x1C8FD8, 0.2f + sm(0.5f, 0.54f, land) * 0.45f);
            c = lerp(c, 0x8FF1FF, clamp(Math.max(g1, g3) * 0.8f + g2 * 0.2f) * fl);
        }
        c = lerp(c, 0xA8F6FF, clamp(band(r - R, 0.09f) + (float) Math.exp(-Math.max(0, r - R) * 1.6f) * 0.25f) * fl);
        float orb = Math.abs(len(cx, (cy - cx * 0.35f) * 3.4f) - 4.4f);
        if (cy - cx * 0.35f > 0 || r > R) c = lerp(c, 0x59D8FF, band(orb, 0.1f) * 0.85f);
        float base = len(cx / 2.5f, (v - 14.3f) / 0.55f) - 1;
        c = lerp(c, lerp(0x0F2740, 0x9BF4FF, band(base + 0.18f, 0.12f)), aa(base * 0.6f));
        return mul(c, 0.9f + 0.12f * (float) Math.sin(v * 22 - t * 6));
    }

    private static int glitch(float u, float v, float t) {
        int fr = (int) (t * 7);
        float row = (float) Math.floor(v * 2.2f), sh = hash((int) row, fr) > 0.82f ? (hash((int) row, fr + 50) - 0.5f) * 3.4f : 0;
        int c = lerp(0x0D0B16, 0x1C1630, v / 16);
        // napis NYX trzy razy, z rozjechanymi kanałami
        float off = 0.16f + (hash(fr, 77) > 0.75f ? 0.35f : 0);
        boolean r = nyx(u + sh + off, v), g = nyx(u + sh, v), b = nyx(u + sh - off, v);
        if (r || g || b) c = (r ? 0xFF2D55 & 0xFF0000 | 0x200010 : 0) | (g ? 0x00F000 : 0) | (b ? 0x0000FF : 0) | (r && g && b ? 0xFFFFFF : 0);
        float blk = hash((int) (u * 0.9f), (int) (v * 2.2f) * 13 + fr);
        if (blk > 0.965f) c = blk > 0.985f ? 0x19F0FF : 0xFF2D9A;
        c = lerp(c, 0xFFFFFF, hash((int) (u * 9) + fr * 7, (int) (v * 9)) * 0.07f);
        return fract(v * 4) < 0.28f ? mul(c, 0.72f) : c;
    }

    /** Litery N, Y, X ustawione pionowo. */
    private static boolean nyx(float u, float v) {
        float x = u - 5, w = 0.42f;
        if (Math.abs(x) > 2.2f) return false;
        if (v > 1.6f && v < 5.4f) return Math.abs(x) > 2.2f - w * 1.7f || Math.abs(x - (v - 3.5f) * 0.95f) < w;
        if (v > 6.1f && v < 9.9f) return v < 8 ? Math.abs(Math.abs(x) - (8 - v) * 0.92f - 0.05f) < w : Math.abs(x) < w * 0.95f;
        if (v > 10.6f && v < 14.4f) return Math.abs(Math.abs(x) - Math.abs(v - 12.5f) * 0.92f) < w;
        return false;
    }

    private static int equalizer(float u, float v, float t) {
        int c = lerp(0x0A0718, 0x180B30, v / 16);
        float f = u / 1.0f;
        int i = (int) Math.floor(f);
        float x = fract(f), h = 0;
        h = 0.22f + 0.75f * Math.abs((float) (Math.sin(t * (2.1f + hash(i, 181) * 2) + i * 1.3f) * 0.6f + Math.sin(t * (4.3f + hash(i, 182) * 2.5f) + i * 2.1f) * 0.4f));
        h *= 1 - Math.abs(i - 4.5f) * 0.06f;
        float base = 10.8f, up = (base - v) / 8.6f, seg = fract((v - base) * 2.3f);
        boolean bar = x > 0.14f && x < 0.86f;
        if (v < base) {
            int col = up < 0.45f ? lerp(0x19E3FF, 0x8A5CFF, up / 0.45f) : lerp(0x8A5CFF, 0xFF3D9A, (up - 0.45f) / 0.45f);
            if (bar && seg > 0.24f) c = up < h ? col : lerp(c, col, 0.1f);
            else if (up < h) c = lerp(c, col, 0.22f);
            if (bar && Math.abs(up - h - 0.05f) < 0.018f) c = 0xFFFFFF;
        } else {
            float d = (v - base) / 8.6f * 1.5f;
            if (bar && seg > 0.24f && d < h) c = lerp(c, lerp(0x19E3FF, 0x8A5CFF, d / 0.45f), clamp(0.42f - d * 0.75f));
        }
        return c;
    }

    private static int heartbeat(float u, float v, float t) {
        int c = lerp(0x060D0A, 0x0B1C14, v / 16);
        float gx = Math.abs(fract(u) - 0.5f), gy = Math.abs(fract(v) - 0.5f);
        if (gx > 0.47f || gy > 0.47f) c = lerp(c, 0x1E5A3C, 0.55f);
        float head = fract(t * 0.35f) * 13 - 1.5f;
        for (int k = 0; k < 2; k++) {
            float y0 = k == 0 ? 6.2f : 11.6f, p = fract(u * 0.2f + k * 0.37f), y;
            if (k == 0) {
                y = y0 - 0.45f * band(p - 0.2f, 0.035f) + 0.6f * band(p - 0.36f, 0.014f) - 3.7f * band(p - 0.41f, 0.02f) + 1.5f * band(p - 0.46f, 0.016f) - 0.75f * band(p - 0.66f, 0.05f);
            } else y = y0 - 1.1f * (float) Math.pow(Math.max(0, Math.sin(p * 6.2832f)), 2) - 0.35f * band(p - 0.5f, 0.06f);
            float d = Math.abs(v - y);
            if (k == 0) {
                // stroma linia: odległość od sąsiednich próbek
                float p2 = fract((u + 0.09f) * 0.2f), y2 = y0 - 0.45f * band(p2 - 0.2f, 0.035f) + 0.6f * band(p2 - 0.36f, 0.014f) - 3.7f * band(p2 - 0.41f, 0.02f) + 1.5f * band(p2 - 0.46f, 0.016f) - 0.75f * band(p2 - 0.66f, 0.05f);
                float lo = Math.min(y, y2), hi = Math.max(y, y2);
                d = v < lo ? lo - v : v > hi ? v - hi : 0;
            }
            float age = head - u;
            if (age < 0) age += 13;
            float on = 0.18f + 0.82f * clamp(1 - age / 9);
            int col = k == 0 ? 0x3DFF8A : 0x36C8FF;
            c = lerp(c, col, clamp((float) Math.exp(-d * 4) * 0.55f) * on);
            c = lerp(c, lerp(col, 0xFFFFFF, 0.55f), aa(d - 0.07f) * on);
            c = lerp(c, 0xFFFFFF, clamp(band(len(u - head, v - y), 0.2f)));
        }
        return c;
    }

    private static int radar(float u, float v, float t) {
        int c = lerp(0x03120B, 0x06291A, noise(u, v));
        float cx = u - 5, cy = v - 7.8f, r = len(cx, cy), an = (float) Math.atan2(cy, cx);
        if (r < 4.4f) {
            c = 0x052014;
            float sw = fract((t * 1.5f - an) / 6.2832f);
            c = lerp(c, 0x25E07C, (float) Math.exp(-sw * 5) * 0.75f);
            c = lerp(c, 0xD6FFE6, sw < 0.006f ? 0.9f : 0);
            float g = Math.min(Math.abs(fract(r / 1.1f + 0.5f) - 0.5f) * 1.1f, Math.min(Math.abs(cx), Math.abs(cy)));
            c = lerp(c, 0x1FA863, band(g, 0.035f) * 0.8f);
            for (int i = 0; i < 6; i++) {
                float pa = hash(i, 191) * 6.2832f, pr = 0.9f + hash(i, 192) * 3, bx = pr * (float) Math.cos(pa), by = pr * (float) Math.sin(pa), q = len(cx - bx, cy - by), on = (float) Math.exp(-fract((t * 1.5f - pa) / 6.2832f) * 2.6f);
                c = lerp(c, i == 0 ? 0xFF5548 : 0xC8FFDC, clamp(aa(q - 0.13f) + (float) Math.exp(-q * 5) * 0.5f) * on);
            }
        }
        c = lerp(c, 0x49F29C, clamp(band(r - 4.4f, 0.08f) + band(r - 4.65f, 0.03f)));
        if (v > 13.4f && v < 14.6f && u > 1 && u < 9) c = lerp(c, 0x2ECC7A, fract(u * 2.4f) < 0.6f && hash((int) (u * 2.4f), (int) (t * 1.5f)) > 0.35f ? 0.75f : 0.12f);
        return c;
    }

    private static int city(float u, float v, float t) {
        int c = lerp(0x0B0826, 0xB02A7A, clamp(v / 11));
        c = lerp(c, 0xFFB36B, band(v - 10.6f, 1.5f) * 0.6f);
        c = stars(c, u, v, v < 5 ? 0.014f : 0, t);
        for (int l = 0; l < 3; l++) {
            float w = 1.55f - l * 0.12f, f = u / w + l * 0.43f;
            int i = (int) Math.floor(f);
            float x = fract(f), top = 6.2f + l * 1.9f + hash(i, 200 + l) * 3.2f - (l == 0 ? 1 : 0);
            if (hash(i, 210 + l) > 0.6f && Math.abs(x - 0.5f) < 0.035f && v > top - 0.9f) c = 0x1A1036;
            if (hash(i, 210 + l) > 0.6f && len((x - 0.5f) * w, v - top + 0.95f) < 0.11f && Math.sin(t * 3 + i) > 0) c = 0xFF3344;
            if (v < top || x < 0.04f || x > 0.96f) continue;
            c = lerp(lerp(0x4B1F63, 0x0B0820, l / 2f), 0xE0559A, l == 0 ? 0.12f : 0);
            float wx = fract(x * 4.5f - 0.25f), wy = fract(v * 2.1f);
            int kx = (int) Math.floor(x * 4.5f - 0.25f), ky = (int) Math.floor(v * 2.1f);
            if (x > 0.1f && x < 0.9f && wx < 0.55f && wy < 0.5f && v > top + 0.35f) {
                float h = hash(i * 31 + kx + l * 400, ky + (hash(i + kx, ky) > 0.93f ? (int) (t * 0.7f) : 0));
                if (h > 0.55f) c = h > 0.9f ? 0x5CF0FF : h > 0.82f ? 0xFF7BC8 : 0xFFD27A;
            }
        }
        // latające auta
        for (int i = 0; i < 3; i++) {
            float p = fract(t * (0.09f + i * 0.035f) + i * 0.37f), x = i % 2 == 0 ? p * 14 - 2 : 12 - p * 14, y = 4.6f + i * 1.3f, dx = (u - x) * (i % 2 == 0 ? 1 : -1);
            if (Math.abs(v - y) < 0.4f && dx < 0.15f && dx > -2.2f) c = lerp(c, i % 2 == 0 ? 0xFF5B5B : 0x9BE8FF, band(v - y, 0.07f) * (1 + dx / 2.2f));
        }
        return c;
    }

    private static int tunnel(float u, float v, float t) {
        float cx = Math.abs(u - 5) / 5, cy = Math.abs(v - 8) / 8, m = Math.max(cx, cy) + 0.001f, dep = 1 / m, side = cx > cy ? cy / m : cx / m;
        float z = fract(dep * 1.6f + t * 0.9f), ring = band(z - 0.5f, 0.09f), ln = band(fract(side * 2.5f + 0.5f) - 0.5f, 0.05f), fog = clamp(m * 1.5f);
        float hue = fract(dep * 0.12f + t * 0.06f + 0.5f);
        int neon = java.awt.Color.HSBtoRGB(0.5f + 0.42f * Math.abs(hue * 2 - 1), 0.8f, 1) & 0xFFFFFF;
        int c = lerp(0x05030F, 0x130A2E, fog);
        c = lerp(c, neon, clamp(ring * 0.95f + ln * 0.5f + band(z - 0.5f, 0.24f) * 0.25f) * fog);
        return lerp(c, 0xFFFFFF, clamp(1 - m * 9));
    }

    // ── wzory ──

    private static int marble(float u, float v, boolean black) {
        float w = fbm(u * 0.35f, v * 0.35f) * 6, n = fbm(u * 0.3f + w * 0.5f, v * 0.3f + w * 0.35f + 7), m = fbm(u * 0.7f - w * 0.3f + 30, v * 0.55f + w * 0.2f);
        float vein = band(n - 0.5f, 0.012f), thin = band(m - 0.5f, 0.008f);
        if (black) {
            int c = lerp(0x08080A, 0x24242B, clamp(n * 1.3f - 0.2f));
            c = lerp(c, 0xB8893A, band(n - 0.5f, 0.035f) * 0.4f);
            return lerp(c, gold(0.4f + noise(u * 2, v * 2) * 0.8f), clamp(vein + thin * 0.75f));
        }
        int c = lerp(0xFFFFFF, 0xD3D6DE, clamp((n - 0.3f) * 1.6f));
        c = lerp(c, 0x9BA1B0, band(n - 0.5f, 0.045f) * 0.55f);
        return lerp(c, 0x5B6172, clamp(vein * 0.85f + thin * 0.55f));
    }

    private static int camo(float u, float v) {
        float px = (float) Math.floor(u * 3.2f) / 3.2f, py = (float) Math.floor(v * 3.2f) / 3.2f;
        float a = fbm(px * 0.42f, py * 0.55f), b = fbm(px * 0.42f + 40, py * 0.55f + 9), d = fbm(px * 0.6f + 80, py * 0.7f);
        int c = 0x6B6F47;
        if (a > 0.5f) c = 0x3C4A2C;
        if (b > 0.545f) c = 0xA29A6B;
        if (d > 0.575f) c = 0x1B2118;
        return mul(c, 0.97f + 0.05f * noise(u * 9, v * 9));
    }

    private static int tiger(float u, float v) {
        float a = Math.abs(u - 5), y = v + 0.5f * noise(u * 0.8f, v * 0.6f);
        int c = lerp(0xFFA32B, 0xD9580E, clamp(noise(u * 0.7f, v * 0.7f) + a * 0.05f));
        c = lerp(c, 0xFFF0D8, sm(3.6f, 5.2f, a) * 0.85f);
        c = mul(c, 0.94f + 0.1f * noise(u * 8, v * 2.5f));
        // pasy schodzące się ku środkowi, zwężane na końcach
        float s = y * 0.78f - a * 0.42f + 0.55f * (float) Math.sin(a * 1.1f + (float) Math.floor(y * 0.4f)) + 0.9f * noise(u * 0.55f + 9, v * 0.45f), f = Math.abs(fract(s) - 0.5f), w = 0.19f * clamp(0.35f + a * 0.45f) * (0.6f + 0.8f * noise(u * 0.9f, v * 0.5f + 20));
        return lerp(c, 0x17100D, aa((f - w) * 1.3f));
    }

    private static int leopard(float u, float v) {
        int c = lerp(0xF0BE6A, 0xC98436, fbm(u * 0.4f, v * 0.4f) * 1.2f);
        float gx = u * 0.78f, gy = v * 0.78f, b1 = 9, b2 = 9;
        int ix = (int) Math.floor(gx), iy = (int) Math.floor(gy), id = 0;
        float bx = 0, by = 0;
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            float px = ix + i + 0.15f + 0.7f * hash(ix + i, iy + j + 300), py = iy + j + 0.15f + 0.7f * hash(ix + i + 77, iy + j + 300), d = len(gx - px, gy - py);
            if (d < b1) {
                b2 = b1;
                b1 = d;
                bx = gx - px;
                by = gy - py;
                id = (ix + i) * 13 + iy + j;
            } else if (d < b2) b2 = d;
        }
        float an = (float) Math.atan2(by, bx), r = 0.3f + 0.09f * noise(an * 1.8f + id + 50, 3) + 0.05f * hash(id, 9);
        if (b1 < r + 0.07f) {
            // rozeta: ciemniejszy środek i przerywany pierścień
            c = lerp(c, 0xA45E22, aa((b1 - r + 0.08f) * 1.3f) * 0.8f);
            boolean gap = Math.sin(an * 3 + id * 2.7f) > 0.72f;
            if (!gap) c = lerp(c, 0x20120B, aa((Math.abs(b1 - r + 0.02f) - 0.085f) * 1.3f));
        } else if (b2 - b1 < 0.09f && noise(u * 1.6f, v * 1.6f) > 0.62f) c = 0x2A180E;
        return mul(c, 0.95f + 0.08f * noise(u * 9, v * 4));
    }

    private static int damask(float u, float v) {
        int bg = lerp(0x5A0F22, 0x3A0815, v / 16), fg = lerp(0xC9973E, 0xF0CE7E, 0.5f + 0.5f * (float) Math.sin((u + v) * 1.3f));
        float sx = u / 3.3334f, sy = v / 4;
        int col = (int) Math.floor(sx);
        if ((col & 1) == 1) sy += 0.5f;
        float x = Math.abs(fract(sx) - 0.5f) * 3.3334f, y = (fract(sy) - 0.5f) * 4;
        // ornament: krople, listki i kropki symetryczne względem osi
        float d = len(x / 0.3f, (y + 0.1f) / 0.85f) - 1;
        d = Math.min(d, (Math.abs(len(x / 0.62f, (y + 0.05f) / 1.22f) - 1) - 0.11f));
        float lx = x - 0.95f, ly = y - 0.35f, l1 = len((lx * 0.8f - ly * 0.6f) / 0.62f, (lx * 0.6f + ly * 0.8f) / 0.2f) - 1;
        float mx = x - 0.85f, my = y + 0.75f, l2 = len((mx * 0.77f + my * 0.64f) / 0.5f, (-mx * 0.64f + my * 0.77f) / 0.17f) - 1;
        d = Math.min(d, Math.min(l1, l2));
        d = Math.min(d, len(x, y + 1.68f) / 0.2f - 1);
        d = Math.min(d, len(x - 0.34f, y - 1.5f) / 0.15f - 1);
        d = Math.min(d, len(x, y - 1.72f) / 0.15f - 1);
        d = Math.min(d, len(x - 1.42f, y - 0.95f) / 0.13f - 1);
        return lerp(bg, fg, aa(d * 0.3f));
    }

    private static int artdeco(float u, float v) {
        // wachlarze w rzędach
        float s = 2.5f, gy = v / (s * 0.5f);
        int c = 0x0C1A24;
        int row = (int) Math.floor(gy);
        for (int k = 0; k < 3; k++) {
            int r = row + 2 - k + 0;
            float oy = r * s * 0.5f, ox = (r & 1) == 0 ? 0 : s / 2, x = u + ox - ((float) Math.floor((u + ox) / s) + 0.5f) * s, y = oy - v, d = len(x, y);
            if (y < 0 || d > s * 0.5f) continue;
            float q = d / (s * 0.5f), an = (float) Math.atan2(x, y);
            c = lerp(0x0E2A3A, 0x071219, q);
            float ln = Math.max(band(q - 0.95f, 0.045f), Math.max(band(q - 0.74f, 0.025f), q < 0.7f ? band((float) Math.sin(an * 7), 0.17f) * sm(0.12f, 0.3f, q) : band(q - 0.84f, 0.02f)));
            return lerp(c, gold(0.55f + 0.35f * (float) Math.sin(v * 0.9f + u * 0.5f)), clamp(Math.max(ln, aa((q - 0.13f) * 1.2f))));
        }
        return c;
    }

    private static int seigaiha(float u, float v) {
        float s = 3.3334f, gy = v / (s * 0.25f);
        int row = (int) Math.floor(gy);
        for (int k = 0; k < 4; k++) {
            int r = row + 4 - k;
            float oy = r * s * 0.25f, ox = (r & 1) == 0 ? 0 : s / 2, x = u + ox - ((float) Math.floor((u + ox) / s) + 0.5f) * s, d = len(x, v - oy);
            // najniższy (bliższy) krąg, który przykrywa punkt
            if (k < 3 && d > s * 0.5f) continue;
            float q = d / (s * 0.5f), f = fract(q * 3.5f + 0.5f);
            int sea = lerp(0x123C7A, 0x0A2350, v / 16);
            return lerp(sea, 0xEDF5FF, aa((Math.abs(f - 0.5f) - 0.2f) * 0.3f + 0.0f));
        }
        return 0x0A2350;
    }

    private static int tartan(float u, float v) {
        float a = tart(u), b = tart(v);
        boolean w = fract((u + v) * 4) < 0.5f;
        int cu = tartC(u), cv = tartC(v), c = w ? cu : cv;
        c = lerp(c, lerp(cu, cv, 0.5f), 0.45f);
        return mul(c, 0.93f + 0.1f * (w ? a : b));
    }

    private static float tart(float x) {
        return 0.5f + 0.5f * (float) Math.sin(x * 30);
    }

    private static int tartC(float x) {
        float f = fract(x / 5) * 5;
        if (f > 0.4f && f < 0.6f || f > 4.4f && f < 4.6f) return 0xF2D16B;
        if (f > 1.4f && f < 2 || f > 3 && f < 3.6f) return 0x101A2E;
        if (f > 2.42f && f < 2.58f) return 0xF4F1E8;
        return f > 2 && f < 3 ? 0x1D4B3A : 0xB01E2E;
    }

    private static int honeycomb(float u, float v, float t) {
        float s = 1.05f, qx = u / s, qy = v / s / 1.1547f * 1.0f;
        // środek najbliższego sześciokąta (dwie przesunięte siatki)
        float ax = Math.round(u / (s * 1.732f)) * s * 1.732f, ay = Math.round(v / (s * 3)) * s * 3;
        float bx = ((float) Math.floor(u / (s * 1.732f)) + 0.5f) * s * 1.732f, by = ((float) Math.floor(v / (s * 3)) + 0.5f) * s * 3;
        boolean A = len(u - ax, v - ay) < len(u - bx, v - by);
        float x = Math.abs(u - (A ? ax : bx)), y = Math.abs(v - (A ? ay : by)), hex = Math.max(x, x * 0.5f + y * 0.866f) - s * 0.866f;
        int id = Math.round((A ? ax : bx) * 7 + (A ? ay : by) * 31);
        float h = hash(id, 220), p = 0.5f + 0.5f * (float) Math.sin(t * (0.6f + h) + h * 40);
        int c = lerp(0xF59E0B, 0xB45309, clamp((v - (A ? ay : by)) * 0.4f + 0.5f + h * 0.2f));
        if (h > 0.72f) c = lerp(0x5A2B08, 0x3A1A04, h);
        else c = lerp(c, 0xFFE27A, p * 0.55f + aa(len(u - (A ? ax : bx) + 0.3f, (v - (A ? ay : by) + 0.35f) * 1.6f) - 0.18f) * 0.6f);
        return lerp(c, 0xFFF0B8, aa(-hex - 0.09f) * 0.95f);
    }

    private static int topo(float u, float v) {
        float h = noise(u * 0.3f + 3, v * 0.3f + 11) * 0.62f + noise(u * 0.62f + 8, v * 0.62f + 2) * 0.22f, f = h * 15, l = Math.abs(fract(f) - 0.5f), g = 0.09f;
        int c = lerp(0x0E2A2A, 0x1D5A4C, sm(0.25f, 0.62f, h));
        c = lerp(c, 0xE6A35C, sm(0.46f, 0.62f, h) * 0.55f);
        boolean thick = (int) Math.floor(f + 0.5f) % 4 == 0;
        return lerp(c, thick ? 0xFFF2D0 : 0xBFE3CF, clamp((l - (0.5f - g * (thick ? 1.5f : 0.9f))) * 14) * (thick ? 0.95f : 0.6f));
    }

    private static final int[] GLASS = {0xE0263C, 0xF59E1B, 0xFFD84A, 0x2FA05A, 0x1E7FD0, 0x5B3FC4, 0xC23F9C, 0x26B3B8};

    private static int stainedglass(float u, float v) {
        float gx = u * 0.62f, gy = v * 0.62f, b1 = 9, b2 = 9;
        int ix = (int) Math.floor(gx), iy = (int) Math.floor(gy), id = 0;
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            float px = ix + i + 0.1f + 0.8f * hash(ix + i, iy + j + 500), py = iy + j + 0.1f + 0.8f * hash(ix + i + 60, iy + j + 500), d = len(gx - px, gy - py);
            if (d < b1) {
                b2 = b1;
                b1 = d;
                id = (ix + i) * 17 + (iy + j) * 5;
            } else if (d < b2) b2 = d;
        }
        int c = GLASS[(int) (hash(id, 6) * 7.99f)];
        // światło wpada od góry, szkło lekko nierówne
        float r = len(u - 5, v - 5.6f);
        c = lerp(c, 0xFFFFFF, clamp(0.45f - r * 0.06f) + 0.14f * noise(u * 3, v * 3));
        c = mul(c, 0.72f + 0.35f * noise(u * 1.2f + id, v * 1.2f));
        float lead = Math.min(b2 - b1, Math.abs(r - 3.1f) * 0.62f);
        if (r < 3.1f) c = lerp(c, 0xFFF0B0, 0.28f);
        return lerp(c, 0x16141A, aa((lead - 0.075f) * 1.6f));
    }

    private static int chrome(float u, float v, float t) {
        float w = fbm(u * 0.3f + t * 0.06f, v * 0.3f), n = fbm(u * 0.35f + w * 3.2f, v * 0.35f - t * 0.05f + w * 2.4f), s = 0.5f + 0.5f * (float) Math.sin(n * 24);
        int c = s < 0.5f ? lerp(0x14161C, 0x7E8798, s * 2) : lerp(0x7E8798, 0xFFFFFF, s * 2 - 1);
        return lerp(c, 0x9CC7FF, sm(0.45f, 0.7f, w) * 0.25f);
    }

    private static int opal(float u, float v, float t) {
        float w = fbm(u * 0.32f + t * 0.05f, v * 0.32f) * 3, a = (float) Math.sin(u * 0.55f + w * 2.1f + t * 0.5f), b = (float) Math.sin(v * 0.42f - w * 1.7f + t * 0.35f), d = (float) Math.sin((u + v) * 0.35f + w * 1.4f - t * 0.4f);
        int c = lerp(0xF7E9FF, 0xB6F3F0, 0.5f + 0.5f * a);
        c = lerp(c, 0xFFC4E4, (0.5f + 0.5f * b) * 0.65f);
        c = lerp(c, 0xC5C9FF, (0.5f + 0.5f * d) * 0.5f);
        return lerp(c, 0xFFFFFF, sm(0.7f, 1, a * b) * 0.7f + sm(0.68f, 0.85f, noise(u * 1.3f + t * 0.2f, v * 1.3f)) * 0.35f);
    }

    private static int oilslick(float u, float v, float t) {
        float w = fbm(u * 0.35f + t * 0.04f, v * 0.35f - t * 0.03f), n = fbm(u * 0.4f + w * 3, v * 0.4f + w * 3), f = n * 3.2f + t * 0.06f;
        float r = 0.5f + 0.5f * (float) Math.cos(6.2832f * f), g = 0.5f + 0.5f * (float) Math.cos(6.2832f * (f + 0.33f)), b = 0.5f + 0.5f * (float) Math.cos(6.2832f * (f + 0.62f));
        int c = ((int) (30 + r * 190) << 16) | ((int) (20 + g * 170) << 8) | (int) (50 + b * 200);
        c = lerp(0x0A0A12, c, 0.35f + 0.65f * sm(0.3f, 0.62f, w));
        return lerp(c, 0xFFFFFF, sm(0.68f, 0.85f, noise(u * 0.8f + w * 4, v * 0.8f)) * 0.35f);
    }

    private static int candy(float u, float v) {
        float s = fract((u + v) * 0.28f), f = Math.abs(s - 0.5f);
        int c = f < 0.25f ? 0xFF4F86 : 0xFFF5FA;
        if (f > 0.4f && f < 0.44f) c = 0x7BE0D2;
        c = mul(c, 0.94f + 0.08f * (float) Math.sin((u + v) * 1.76f + 1));
        // lizak
        float cx = u - 5, cy = v - 6.6f, r = len(cx, cy);
        if (Math.abs(cx) < 0.24f && v > 9 && v < 14.6f) c = lerp(0xFFFFFF, 0xD7DDE8, clamp(cx * 2 + 0.5f));
        c = lerp(c, 0x5A1440, clamp(1 - (r - 3.05f) * 2.6f) * 0.3f);
        if (r < 3.2f) {
            float sp = fract((float) Math.atan2(cy, cx) / 6.2832f * 3 + r * 0.42f);
            int l = sp < 0.34f ? 0xFF3D7F : sp < 0.67f ? 0xFFE45C : 0x46D4E8;
            l = lerp(l, 0xFFFFFF, band(fract(sp * 3) - 0.02f, 0.06f) * 0.8f + aa(len((cx + 1.2f) * 0.9f, (cy + 1.5f) * 1.8f) - 0.6f) * 0.5f);
            c = lerp(c, mul(l, 1.05f - 0.03f * r * r * 0.6f), aa(r - 3.05f));
        }
        return c;
    }

    // ── narzędzia ──

    /** Czteroramienny błysk, który co chwilę się zapala. */
    private static int sparkle(int c, float x, float y, float t) {
        x = Math.abs(x);
        y = Math.abs(y);
        if (x > 1.1f || y > 1.1f) return c;
        float s = Math.max(0, (float) Math.sin(t * 1.9f));
        s *= s;
        return s < 0.02f ? c : lerp(c, 0xFFFFFF, clamp((0.05f * s / (x * y * 6 + 0.02f) - 0.15f) * clamp(1.1f * s - Math.max(x, y))));
    }

    /** Gwiazdy na siatce co ~0,17 jednostki, każda miga w swoim rytmie. */
    private static int stars(int c, float u, float v, float density, float t) {
        if (density <= 0) return c;
        float gx = u * 4, gy = v * 4;
        int ix = (int) Math.floor(gx), iy = (int) Math.floor(gy);
        float h = hash(ix + 900, iy + 900);
        if (h > density * 3) return c;
        float k = h / (density * 3), d = len(gx - ix - 0.5f, gy - iy - 0.5f), tw = 0.6f + 0.4f * (float) Math.sin(t * (1 + k * 3) + k * 50);
        return lerp(c, k < 0.3f ? 0xCFE0FF : 0xFFFFFF, clamp(1.15f - d / (0.22f + 0.28f * k)) * tw);
    }

    private static float starD(float x, float y, float R, float r, int n, float rot) {
        float an = (float) Math.atan2(x, -y) + rot, step = 6.2832f / n;
        an = Math.abs(an - (float) Math.floor(an / step + 0.5f) * step);
        float l = len(x, y), px = l * (float) Math.sin(an), py = l * (float) Math.cos(an), qx = r * (float) Math.sin(step / 2), qy = r * (float) Math.cos(step / 2);
        // odcinek od wierzchołka (0, R) do wklęsłości (qx, qy)
        float ex = qx, ey = qy - R, s = ex * (py - R) - ey * px;
        return seg(px, py, 0, R, qx, qy) * (s > 0 ? 1 : -1);
    }

    /** Odległość od wielokąta (ujemna w środku). */
    private static float poly(float x, float y, float[] p) {
        float d = 1e9f;
        boolean in = false;
        for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
            float ax = p[j], ay = p[j + 1], bx = p[i], by = p[i + 1];
            // odcinek na osi symetrii to nie krawędź
            if (!(ax == 0 && bx == 0)) d = Math.min(d, seg(x, y, ax, ay, bx, by));
            if (by > y != ay > y && x < (ax - bx) * (y - by) / (ay - by) + bx) in = !in;
        }
        return in || x == 0 && d > 0 && inside0(y, p) ? -d : d;
    }

    private static boolean inside0(float y, float[] p) {
        return p[0] == 0 && y > p[1] && y < p[p.length - 1];
    }

    private static float seg(float x, float y, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay, l = dx * dx + dy * dy, f = l < 1e-9f ? 0 : clamp(((x - ax) * dx + (y - ay) * dy) / l);
        return len(x - ax - dx * f, y - ay - dy * f);
    }

    private static float fbm(float x, float y) {
        return noise(x, y) * 0.53f + noise(x * 2.03f + 17, y * 2.03f + 5) * 0.27f + noise(x * 4.1f + 3, y * 4.1f + 31) * 0.14f + noise(x * 8.2f + 41, y * 8.2f + 13) * 0.06f;
    }

    /** Wygładzona krawędź: 1 w środku (d < 0), 0 na zewnątrz. */
    private static float aa(float d) {
        return clamp(0.5f - d * 8);
    }

    private static float sm(float a, float b, float x) {
        float f = clamp((x - a) / (b - a));
        return f * f * (3 - 2 * f);
    }

    private static float len(float x, float y) {
        return (float) Math.sqrt(x * x + y * y);
    }

    private static float fract(float x) {
        return x - (float) Math.floor(x);
    }

    private static float clamp(float x) {
        return x < 0 ? 0 : Math.min(x, 1);
    }

    private static float band(float d, float w) {
        return NyxCapes.band(d, w);
    }

    private static float hash(int x, int y) {
        return NyxCapes.hash(x, y);
    }

    private static float noise(float x, float y) {
        return NyxCapes.noise(x, y);
    }

    private static int lerp(int a, int b, float t) {
        return NyxCapes.lerp(a, b, t);
    }

    private static int mul(int c, float k) {
        return NyxCapes.mul(c, Math.max(0, k));
    }
}
