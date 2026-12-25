#version 150

// Nyx – atmosfera: mgła w oddali, mgła ścieląca się przy ziemi i promienie światła między blokami.
// Wynik jest nakładany na obraz: rgb już pomnożone przez krycie.

#moj_import <nyx:env.glsl>

uniform sampler2D Depth;
uniform sampler2D Env;

#ifdef NYX_UBO
layout(std140) uniform AtmoConfig {
    mat4 InvViewProj;
    vec4 Cam;    // xz: ułamek pozycji kamery, y: wysokość nad gruntem, w: czas
    vec4 Block;  // xy: blok kamery (mod 4096), z: jasność dnia, w: proporcje ekranu
    vec4 Sun;    // kierunek słońca albo księżyca, w: siła światła
    vec4 SunUv;  // xy: miejsce na ekranie, z: widoczność promieni, w: kroki
    vec4 SunCol; // kolor światła
    vec4 Tint;   // kolor nastroju, w: jego udział
    vec4 Params; // mgła w oddali, mgła przy ziemi, promienie
};
#else
uniform mat4 InvViewProj;
uniform vec4 Cam;
uniform vec4 Block;
uniform vec4 Sun;
uniform vec4 SunUv;
uniform vec4 SunCol;
uniform vec4 Tint;
uniform vec4 Params;
#endif

in vec2 texCoord;

out vec4 fragColor;

float hash(ivec2 p) {
    // wzór powtarza się co 4096 bloków, więc przejście kamery przez tę granicę go nie przestawia
    uint h = uint(p.x & 511) * 374761393u + uint(p.y & 511) * 668265263u;
    h = (h ^ (h >> 13)) * 1274126177u;
    h ^= h >> 16;
    return float(h & 0xFFFFFFu) / 16777216.0;
}

float noise(vec2 p) {
    vec2 f = fract(p);
    ivec2 i = ivec2(floor(p));
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + ivec2(1, 0)), f.x), mix(hash(i + ivec2(0, 1)), hash(i + ivec2(1, 1)), f.x), f.y);
}

void main() {
    float depth = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
    bool sky = depth >= 0.99999;
    vec4 p = InvViewProj * vec4(vec3(texCoord, depth) * 2.0 - 1.0, 1.0);
    vec3 P = p.xyz / p.w;
    float dist = sky ? 400.0 : length(P);
    vec3 V = normalize(P);
    float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));

    // mgła w oddali; na niebie tylko pas nad horyzontem
    float far = Params.x * Params.x * 0.022;
    float haze = 1.0 - exp(-pow(max(dist - 6.0, 0.0) * far, 1.25));
    if (sky) haze *= Tint.w * exp(-max(V.y, 0.0) * 9.0);

    // mgła przy ziemi: gęstość maleje z wysokością, liczymy ją wzdłuż całego promienia
    float ground = 0.0;
    if (Params.y > 0.005) {
        const float F = 0.62;
        float len = min(dist, 90.0), a = max(Cam.y, 0.0), b = max(Cam.y + V.y * len, 0.0), d = (b - a) * F;
        float mean = exp(-a * F) * (abs(d) < 0.001 ? 1.0 : (1.0 - exp(-d)) / d);
        // kłęby: szum w miejscu, gdzie promień wchodzi w warstwę mgły
        float reach = V.y < -0.01 ? min(len, max(Cam.y - 0.6, 0.0) / -V.y) : len;
        vec2 w = V.xz * max(reach, 2.0) + Cam.xz + Block.xy;
        float puff = noise(w * 0.125 + vec2(Cam.w * 0.06, Cam.w * 0.025)) * 0.65 + noise(w * 0.375 - vec2(Cam.w * 0.05, Cam.w * 0.09)) * 0.35;
        float near = smoothstep(1.5, 7.0, len);
        ground = (1.0 - exp(-mean * len * Params.y * 0.16 * (0.25 + 1.5 * puff * puff * 2.0))) * near;
    }
    float amount = 1.0 - (1.0 - min(haze, 0.8)) * (1.0 - min(ground, 0.72));

    // kolor: niebo przy horyzoncie w tę stronę, zabarwione nastrojem; pod słońce mgła świeci
    vec3 horizon = nyx_env(Env, normalize(vec3(V.x, 0.12, V.z)));
    vec3 fog = mix(horizon, Tint.rgb * (0.16 + 0.84 * Block.z), Tint.w);
    float toward = max(dot(V, Sun.xyz), 0.0);
    fog += SunCol.rgb * Sun.w * (pow(toward, 6.0) * 0.30 + pow(toward, 40.0) * 0.25) * (0.35 + Params.z);

    // promienie: idziemy po obrazie w stronę słońca i liczymy, ile po drodze jest odsłoniętego nieba
    vec3 rays = vec3(0.0);
    if (Params.z > 0.005 && SunUv.z > 0.003) {
        vec2 dir = SunUv.xy - texCoord;
        float away = length(dir * vec2(Block.w, 1.0));
        float fall = max(exp(-away * 1.9) - 0.07, 0.0) * 1.08;
        if (fall > 0.0) {
            int steps = int(SunUv.w);
            vec2 stp = dir / float(steps) * min(1.0, 0.95 / max(away, 0.001));
            vec2 uv = texCoord + stp * dither;
            float sum = 0.0, weight = 1.0, total = 0.0;
            for (int i = 0; i < steps; i++) {
                vec2 q = clamp(uv, 0.001, 0.999);
                sum += textureLod(Depth, q, 0.0).r >= 0.99999 ? weight : 0.0;
                total += weight;
                weight *= 0.965;
                uv += stp;
            }
            float s = sum / total;
            rays = SunCol.rgb * s * s * fall * SunUv.z * Params.z * (sky ? 0.42 : 0.9);
        }
    }

    amount = clamp(amount + (dither - 0.5) / 255.0, 0.0, 0.9);
    fragColor = vec4(fog * amount + rays + (dither - 0.5) / 255.0, amount);
}
