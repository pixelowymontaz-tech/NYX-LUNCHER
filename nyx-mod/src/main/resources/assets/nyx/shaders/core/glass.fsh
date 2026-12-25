#version 150

// Nyx – szklana postać. Każda część ciała to blok szkła: tło załamuje się na fazowanych krawędziach,
// w środku widać tylne krawędzie, a ściany odbijają niebo.

#moj_import <nyx:env.glsl>

uniform sampler2D Sampler0; // obraz świata bez postaci
uniform sampler2D Sampler3; // panorama nieba

in vec3 vWorld;
in vec3 vNormal;
in vec3 vView;
in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

// ściana na skórce: xy – róg, zw – rozmiar; zwraca też grubość bryły za tą ścianą
bool box(vec2 p, vec2 o, vec3 s, out vec4 face, out float deep) {
    vec2 q = p - o;
    if (q.x < 0.0 || q.y < 0.0 || q.x > 2.0 * (s.x + s.z) || q.y > s.y + s.z) return false;
    if (q.y < s.z) {
        if (q.x < s.z || q.x > s.z + 2.0 * s.x) return false;
        face = vec4(o + vec2(q.x < s.z + s.x ? s.z : s.z + s.x, 0.0), s.xz);
        deep = s.y;
        return true;
    }
    float y = o.y + s.z;
    if (q.x < s.z) face = vec4(o.x, y, s.zy);
    else if (q.x < s.z + s.x) face = vec4(o.x + s.z, y, s.xy);
    else if (q.x < 2.0 * s.z + s.x) face = vec4(o.x + s.z + s.x, y, s.zy);
    else face = vec4(o.x + 2.0 * s.z + s.x, y, s.xy);
    deep = face.z == s.x && q.x >= s.z && (q.x < s.z + s.x || q.x >= 2.0 * s.z + s.x) ? s.z : s.x;
    return true;
}

float line(float d, float w) {
    return exp(-d * d / (w * w));
}

void main() {
    // ze współrzędnych skórki wiadomo, na której ścianie której części ciała jesteśmy
    vec2 p = vUv * 64.0;
    vec2 c = clamp(p, vec2(0.02), vec2(63.98));
#ifdef SLIM
    float aw = 3.0;
#else
    float aw = 4.0;
#endif
    vec4 f = vec4(0.0);
    float deep = 4.0;
    bool ok = box(c, vec2(0.0, 0.0), vec3(8.0, 8.0, 8.0), f, deep)
           || box(c, vec2(16.0, 16.0), vec3(8.0, 12.0, 4.0), f, deep)
           || box(c, vec2(40.0, 16.0), vec3(aw, 12.0, 4.0), f, deep)
           || box(c, vec2(32.0, 48.0), vec3(aw, 12.0, 4.0), f, deep)
           || box(c, vec2(0.0, 16.0), vec3(4.0, 12.0, 4.0), f, deep)
           || box(c, vec2(16.0, 48.0), vec3(4.0, 12.0, 4.0), f, deep);
    if (!ok) discard;

    vec3 N = normalize(vNormal);
    vec3 V = normalize(vWorld);
    if (dot(N, V) > 0.0) N = -N;

    // układ ściany: ile świata przypada na piksel skórki wzdłuż u i v
    vec3 dx = dFdx(vWorld), dy = dFdy(vWorld);
    vec2 ux = dFdx(p), uy = dFdy(p);
    float det = ux.x * uy.y - uy.x * ux.y;
    det = abs(det) < 1e-9 ? 1e-9 : det;
    vec3 T = (dx * uy.y - dy * ux.y) / det, B = (dy * ux.x - dx * uy.x) / det;
    float unit = max(length(T), 1e-5);
    T /= unit;
    B = normalize(B);

    vec2 q = clamp(p - f.xy, vec2(0.0), f.zw);
    vec2 e = min(q, f.zw - q);
    vec2 side = vec2(q.x < f.z * 0.5 ? -1.0 : 1.0, q.y < f.w * 0.5 ? -1.0 : 1.0);
    // faza szerokości ~0,8 piksela
    vec2 bevel = side * pow(clamp(1.0 - e / 0.8, 0.0, 1.0), vec2(1.6));
    vec3 M = normalize(N + T * bevel.x * 0.9 + B * bevel.y * 0.9);
    float edge = min(e.x, e.y);

    // promień w środku bryły: gdzie wychodzi i jak blisko tylnych krawędzi
    vec3 I = refract(V, N, 1.0 / 1.25);
    vec3 ray = vec3(dot(I, T), dot(I, B), max(-dot(I, N), 0.05));
    vec3 lim = vec3(ray.x > 0.0 ? f.z - q.x : q.x, ray.y > 0.0 ? f.w - q.y : q.y, deep) / max(abs(ray), vec3(1e-4));
    float len = min(lim.x, min(lim.y, lim.z));
    vec3 at = vec3(q, 0.0) + ray * len;
    vec3 back = min(at, vec3(f.zw, deep) - at);
    // odległość od najbliższej krawędzi na ścianie wyjścia (druga najmniejsza współrzędna)
    float inner = max(min(back.x, back.y), min(max(back.x, back.y), back.z));
    vec3 exitN = lim.x <= lim.y && lim.x <= lim.z ? T * sign(ray.x) : lim.y <= lim.z ? B * sign(ray.y) : -N;

    // tło załamane na fazach i lekko przesunięte przez grubość szkła
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 uv = gl_FragCoord.xy / size;
    float near = clamp(3.0 / max(length(vWorld), 0.6), 0.25, 3.0);
    vec2 su = vec2(ux.x, uy.x), sv = vec2(ux.y, uy.y);
    su /= max(length(su), 1e-5);
    sv /= max(length(sv), 1e-5);
    vec2 off = (su * bevel.x + sv * bevel.y) * 0.045 * near + vView.xy * 0.018 * near * min(len, 8.0) / 8.0;
    if (inner < 0.6) off += (su * ray.x + sv * ray.y) * 0.02 * near;
    vec3 bg = vec3(0.0);
    for (int i = 0; i < 5; i++) {
        vec2 o = i == 0 ? vec2(0.0) : vec2(i == 1 || i == 3 ? 1.0 : -1.0, i < 3 ? 1.0 : -1.0) * 0.0016 * near;
        // lekkie rozszczepienie barw na krawędziach
        vec2 a = clamp(uv + off + o, vec2(0.002), vec2(0.998));
        bg += vec3(textureLod(Sampler0, clamp(a + off * 0.12, vec2(0.002), vec2(0.998)), 0.0).r, textureLod(Sampler0, a, 0.0).g,
                   textureLod(Sampler0, clamp(a - off * 0.12, vec2(0.002), vec2(0.998)), 0.0).b);
    }
    bg /= 5.0;

    float cosv = clamp(-dot(V, M), 0.0, 1.0);
    float fres = 0.05 + 0.95 * pow(1.0 - cosv, 4.0);
    vec3 refl = nyx_env(Sampler3, reflect(V, M));
    // odbicie od tylnej ścianki: niebo świeci przez szkło
    vec3 glow = nyx_env(Sampler3, normalize(reflect(I, exitN) + vec3(0.0, 0.15, 0.0)));

    vec3 tint = vColor.rgb;
    vec3 col = bg * mix(vec3(1.0), tint, 0.55) * 0.92 + tint * 0.035;
    col += glow * (0.20 + 0.60 * pow(1.0 - abs(dot(I, exitN)), 1.6));
    col = mix(col, refl * 1.08, clamp(fres * 0.9 + 0.05, 0.0, 0.85));
    // jasne krawędzie: przednie ostre, tylne miękkie
    float front = line(edge - 0.22, 0.20) + 0.35 * line(edge - 0.85, 0.16);
    vec3 shine = mix(vec3(1.0), refl, 0.45) * (0.75 + 0.6 * dot(refl, vec3(0.333)));
    col = mix(col, shine, clamp(front * 0.55 + line(inner, 0.42) * 0.42, 0.0, 0.85));
    fragColor = vec4(col, 1.0);
}
