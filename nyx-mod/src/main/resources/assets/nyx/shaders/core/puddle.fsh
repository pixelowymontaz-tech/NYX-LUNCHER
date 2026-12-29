#version 150

// Nyx – szklana kałuża: płaska kropla płynnego szkła na ziemi. Brzeg jest wypukły i mocno zagina obraz,
// po środku biegną fale, a całość odbija niebo.

#moj_import <nyx:env.glsl>

uniform sampler2D Sampler0; // obraz świata
uniform sampler2D Sampler3; // panorama nieba

in vec3 vWorld;
in vec3 vNormal; // x, z – kierunek na zewnątrz, y – tęczowy połysk
in vec2 vUv;     // x – odległość od brzegu (bloki), y – faza fal
in vec4 vColor;
flat in vec3 vX, vZ;

out vec4 fragColor;

vec3 scene(vec2 uv) {
    return textureLod(Sampler0, clamp(uv, vec2(0.002), vec2(0.998)), 0.0).rgb;
}

void main() {
    float d = vUv.x, px = max(fwidth(d), 1e-4);
    if (d < 0.0) discard;
    // kierunek, w którym biegną fale
    vec2 wx = dFdx(vWorld.xz), wy = dFdy(vWorld.xz);
    float det = wx.x * wy.y - wx.y * wy.x, fx = dFdx(vUv.y), fy = dFdy(vUv.y);
    det = abs(det) < 1e-10 ? 1e-10 : det;
    vec2 dir = vec2(fx * wy.y - fy * wx.y, fy * wx.x - fx * wy.x) / det;
    dir /= max(length(dir), 1e-4);

    float bevel = pow(clamp(1.0 - d / 0.17, 0.0, 1.0), 1.5);
    float dist = max(length(vWorld), 0.1), calm = clamp(1.0 - fwidth(vUv.y) * 0.5, 0.0, 1.0);
    float wave = cos(vUv.y) * calm, crest = pow(max(sin(vUv.y), 0.0), 6.0) * calm;
    vec2 tilt = normalize(vNormal.xz + vec2(1e-5)) * bevel * 1.35 - dir * wave * 0.16 * smoothstep(0.0, 0.2, d);
    vec3 N = normalize(vec3(tilt.x, 1.0, tilt.y)), V = vWorld / dist;

    vec2 size = vec2(textureSize(Sampler0, 0)), uv = gl_FragCoord.xy / size;
    vec3 raw = textureLod(Sampler0, uv, 0.0).rgb;
    vec2 off = (vX * tilt.x + vZ * tilt.y).xy * vec2(size.y / size.x, 1.0) * -0.075 * clamp(3.5 / dist, 0.2, 1.6);
    vec3 bg = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        vec2 o = off * (0.92 + 0.08 * float(i));
        bg += vec3(scene(uv + o * 0.88).r, scene(uv + o).g, scene(uv + o * 1.12).b);
    }
    bg /= 3.0;

    vec3 tint = vColor.rgb;
    float up = clamp(-dot(V, N), 0.0, 1.0);
    vec3 film = 0.5 + 0.5 * cos(6.2831853 * (d * 1.6 + up * 0.7 + vUv.y * 0.02 + vec3(0.0, 0.33, 0.67)));
    vec3 paint = mix(tint, film, clamp(vNormal.y, 0.0, 1.0));
    vec3 R = reflect(V, N);
    R.y = abs(R.y);
    vec3 refl = nyx_env(Sampler3, R);

    vec3 col = bg * mix(vec3(1.0), tint, 0.30) * 1.04 + paint * 0.045;
    col = mix(col, refl * mix(vec3(1.0), paint * 1.3, 0.35), (0.06 + 0.94 * pow(1.0 - up, 4.0)) * 0.70);
    // światło skupione na grzbietach fal i na brzegu
    col += paint * crest * 0.16;
    col += paint * bevel * 0.22;
    col += mix(vec3(1.0), paint, 0.45) * (exp(-pow((d - 0.035) / 0.022, 2.0)) * 0.50 + exp(-pow((d - 0.15) / 0.05, 2.0)) * 0.12);
    col += vec3(1.0) * (pow(max(dot(R, normalize(vec3(0.45, 0.80, 0.30))), 0.0), 90.0) * 0.9
                      + pow(max(dot(R, normalize(vec3(-0.55, 0.60, -0.50))), 0.0), 60.0) * 0.35);

    fragColor = vec4(mix(raw, col, vColor.a * smoothstep(0.0, px * 1.6, d)), 1.0);
}
