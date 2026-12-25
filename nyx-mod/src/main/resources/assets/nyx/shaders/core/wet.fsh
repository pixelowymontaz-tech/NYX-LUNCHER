#version 150

// Nyx – mokry świat. Dla każdego piksela gruntu, na który pada deszcz, liczymy kałuże, kręgi i odbicie:
// promień idzie po obrazie i głębi (świat, postać), a co poza ekranem – bierzemy z panoramy nieba.

#moj_import <nyx:env.glsl>

uniform sampler2D Scene;
uniform sampler2D Depth;
uniform sampler2D Env;
uniform sampler2D Heights;

#ifdef NYX_UBO
layout(std140) uniform WetConfig {
    mat4 ViewProj;
    mat4 InvViewProj;
    vec4 Cam;    // xz: ułamek pozycji kamery, y: wysokość, w: czas
    vec4 Block;  // xy: blok kamery (mod 4096), z: siła mokrości, w: suche biomy też mokre
    vec4 Params; // odbicie, kałuże, kręgi, deszcz
    vec4 Extra;  // x: kroki promienia
};
#else
uniform mat4 ViewProj;
uniform mat4 InvViewProj;
uniform vec4 Cam;
uniform vec4 Block;
uniform vec4 Params;
uniform vec4 Extra;
#endif

in vec2 texCoord;

out vec4 fragColor;

const float RADIUS = 110.0;

float hash(ivec2 p, int s) {
    uint h = uint(p.x) * 374761393u + uint(p.y) * 668265263u + uint(s) * 2246822519u;
    h = (h ^ (h >> 13)) * 1274126177u;
    h ^= h >> 16;
    return float(h & 0xFFFFFFu) / 16777216.0;
}

float noise(vec2 p, int s) {
    vec2 f = fract(p);
    ivec2 i = ivec2(floor(p));
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i, s), hash(i + ivec2(1, 0), s), f.x), mix(hash(i + ivec2(0, 1), s), hash(i + ivec2(1, 1), s), f.x), f.y);
}

vec3 position(vec2 uv, float depth) {
    vec4 p = InvViewProj * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

float depthAt(vec2 uv) {
    return textureLod(Depth, uv, 0.0).r;
}

// odległość wzdłuż osi kamery (w przestrzeni przycięcia)
float linear(vec2 uv, float depth) {
    vec4 n = vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return 1.0 / dot(vec4(InvViewProj[0].w, InvViewProj[1].w, InvViewProj[2].w, InvViewProj[3].w), n);
}

// nachylenie wody od kręgów po kroplach
vec2 ripples(vec2 p, float time) {
    vec2 sum = vec2(0.0);
    for (int k = 0; k < 3; k++) {
        vec2 q = p * (0.62 + 0.21 * float(k)) + vec2(3.7, 8.1) * float(k);
        ivec2 c = ivec2(floor(q));
        float t = time * (0.75 + 0.2 * float(k)) + hash(c, 11 + k);
        int n = int(floor(t)) & 1023;
        t = fract(t);
        if (hash(c, 100 + n * 3 + k) > Params.w * 0.85) continue;
        vec2 o = fract(q) - 0.5 - (vec2(hash(c, 37 + n), hash(c, 71 + n)) - 0.5) * 0.36;
        float d = length(o), r = t * 0.32, w = (d - r) / 0.055;
        sum += o / max(d, 0.001) * sin(w * 3.0) * exp(-w * w) * (1.0 - t) * (1.0 - t);
    }
    return sum;
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    float depth = texelFetch(Depth, px, 0).r;
    if (depth >= 0.99999) discard;
    vec3 P = position(texCoord, depth);
    float dist = length(P);
    if (dist > RADIUS) discard;

    // pod gołym niebem? (mapa wysokości: R,G – wysokość, B – rodzaj gruntu)
    vec2 xz = P.xz + Cam.xz;
    ivec2 col = ivec2(floor(xz)) + ivec2(Block.xy);
    vec4 hm = texelFetch(Heights, col & 255, 0);
    int kind = int(hm.b * 255.0 + 0.5);
    if (kind == 0 || kind == 2 && Block.w < 0.5) discard;
    float top = floor(hm.r * 255.0 + 0.5) * 256.0 + floor(hm.g * 255.0 + 0.5) - 2048.0;
    float y = P.y + Cam.y, eps = 0.03 + dist * 0.0012;
    if (y > top + eps || y < top - 0.98) discard;

    // na pełnym bloku to na pewno jego wierzch; na schodach i płytach sprawdzamy, czy ściana patrzy w górę
    bool flat_ = abs(y - top) < eps;
    if (!flat_) {
        vec2 ts = 1.0 / vec2(textureSize(Depth, 0));
        vec3 l = P - position(texCoord - vec2(ts.x, 0.0), texelFetch(Depth, px - ivec2(1, 0), 0).r);
        vec3 r = position(texCoord + vec2(ts.x, 0.0), texelFetch(Depth, px + ivec2(1, 0), 0).r) - P;
        vec3 d = P - position(texCoord - vec2(0.0, ts.y), texelFetch(Depth, px - ivec2(0, 1), 0).r);
        vec3 u = position(texCoord + vec2(0.0, ts.y), texelFetch(Depth, px + ivec2(0, 1), 0).r) - P;
        vec3 n = normalize(cross(dot(l, l) < dot(r, r) ? l : r, dot(d, d) < dot(u, u) ? d : u));
        if (abs(n.y) < 0.75) discard;
    }

    float fade = 1.0 - smoothstep(RADIUS * 0.7, RADIUS, dist);
    float wet = Block.z * fade;
    vec3 base = texelFetch(Scene, px, 0).rgb;
    float lum = dot(base, vec3(0.299, 0.587, 0.114));

    // kałuże zbierają się na pełnych, płaskich blokach
    vec2 w = xz + Block.xy;
    float field = noise(w * 0.17, 1) * 0.62 + noise(w * 0.43, 2) * 0.27 + noise(w * 1.3, 3) * 0.11;
    float level = mix(0.86, 0.14, Params.y);
    float puddle = Params.y < 0.005 ? 0.0 : smoothstep(level - 0.015, level + 0.045, field) * (flat_ ? 1.0 : 0.0);

    // mokry kamień odbija nierówno, w kratkę pikseli tekstury; woda jest gładka
    ivec2 texel = ivec2(floor(w * 16.0));
    float calm = 1.0 / (1.0 + dist * 0.05);
    vec2 rough = (vec2(hash(texel, 5), hash(texel, 6)) - 0.5) * 0.13 * calm;
    vec2 waves = (vec2(noise(w * 1.1 + Cam.w * 0.35, 7), noise(w * 1.1 - Cam.w * 0.3, 8)) - 0.5) * 0.022 * calm;
    vec2 rings = ripples(w, Cam.w) * 0.24 * Params.z * calm;
    vec2 slope = mix(rough, waves + rings, puddle);
    vec3 N = normalize(vec3(slope.x, 1.0, slope.y));
    vec3 V = P / dist;
    if (dot(V, N) > -0.02) N = vec3(0.0, 1.0, 0.0);
    vec3 R = reflect(V, N);
    R.y = max(R.y, 0.01);
    R = normalize(R);

    float cosv = clamp(-dot(V, N), 0.0, 1.0);
    float fres = pow(1.0 - cosv, 2.2);
    float mirror = mix(mix(0.08, 0.66, fres) * (0.55 + 0.9 * lum), mix(0.5, 1.0, fres), puddle) * Params.x * wet;
    vec3 ground = base * mix(1.0, mix(0.72, 0.55, puddle), wet);
    if (mirror < 0.01) {
        fragColor = vec4(ground, 1.0);
        return;
    }

    // promień po ekranie
    int steps = int(Extra.x);
    vec3 origin = P + vec3(0.0, 0.02 + dist * 0.002, 0.0);
    float t = 0.0, stp = 0.12 + dist * 0.01, grow = pow(260.0, 1.0 / float(steps));
    float jitter = 0.6 + 0.8 * fract(52.9829189 * fract(dot(vec2(px), vec2(0.06711056, 0.00583715))));
    float hit = 0.0;
    vec2 huv = vec2(0.0);
    stp *= jitter;
    for (int i = 0; i < steps; i++) {
        float t1 = t + stp;
        vec4 c = ViewProj * vec4(origin + R * t1, 1.0);
        if (c.w <= 0.05) break;
        vec2 uv = c.xy / c.w * 0.5 + 0.5;
        if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) break;
        float sd = depthAt(uv);
        float gap = c.w - linear(uv, sd);
        if (sd < 0.99999 && gap > 0.0 && gap < stp * 1.4 + 0.25) {
            // dokładne miejsce trafienia
            float a = t, b = t1;
            for (int k = 0; k < 5; k++) {
                float m = (a + b) * 0.5;
                c = ViewProj * vec4(origin + R * m, 1.0);
                uv = c.xy / c.w * 0.5 + 0.5;
                if (c.w - linear(uv, depthAt(uv)) > 0.0) b = m;
                else a = m;
            }
            huv = uv;
            hit = 1.0;
            break;
        }
        t = t1;
        stp *= grow;
    }

    vec3 sky = nyx_env(Env, R);
    // niebo widoczne na ekranie bierzemy z ekranu (słońce, chmury, gwiazdy)
    vec4 inf = ViewProj * vec4(R, 0.0);
    if (hit < 0.5 && inf.w > 0.0) {
        vec2 uv = inf.xy / inf.w * 0.5 + 0.5;
        vec2 e = min(uv, 1.0 - uv);
        float k = smoothstep(0.0, 0.10, min(e.x, e.y));
        if (k > 0.0 && depthAt(uv) >= 0.99999) sky = mix(sky, textureLod(Scene, uv, 0.0).rgb, k);
    }
    vec3 refl = sky;
    if (hit > 0.5) {
        vec2 e = min(huv, 1.0 - huv);
        refl = mix(sky, textureLod(Scene, huv, 0.0).rgb, smoothstep(0.0, 0.05, min(e.x, e.y)));
    }
    // cienkie, jasne grzbiety kręgów
    refl += vec3(0.5) * puddle * Params.z * clamp(dot(rings, vec2(0.7, 0.7)) * 4.0, 0.0, 0.35);
    fragColor = vec4(mix(ground, refl, clamp(mirror, 0.0, 1.0)), 1.0);
}
