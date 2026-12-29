#version 150

// Nyx – szklana bańka: cienka powłoka, która przy brzegach zagina obraz, odbija niebo i mieni się kolorami.

#moj_import <nyx:env.glsl>

uniform sampler2D Sampler0; // obraz świata
uniform sampler2D Sampler3; // panorama nieba

in vec3 vWorld;
in vec3 vNormal;
in vec3 vView;
in vec2 vUv;    // x – wysokość nad ziemią, y – siła tęczowej powłoki
in vec4 vColor; // kolor szkła, a – widoczność

out vec4 fragColor;

vec3 scene(vec2 uv) {
    return textureLod(Sampler0, clamp(uv, vec2(0.002), vec2(0.998)), 0.0).rgb;
}

void main() {
    vec3 N = normalize(vNormal), V = normalize(vWorld);
    vec2 n = normalize(vView).xy;
    float inside = step(0.0, dot(N, V));
    N *= 1.0 - 2.0 * inside;
    n *= 1.0 - 2.0 * inside;
    float rim = 1.0 - clamp(-dot(V, N), 0.0, 1.0);

    vec2 size = vec2(textureSize(Sampler0, 0)), uv = gl_FragCoord.xy / size;
    vec3 raw = textureLod(Sampler0, uv, 0.0).rgb;
    float near = clamp(3.5 / max(length(vWorld), 0.8), 0.2, 1.6);
    // im bliżej brzegu, tym mocniej widać to, co po drugiej stronie
    vec2 off = -n * vec2(size.y / size.x, 1.0) * (0.02 * rim + 0.17 * pow(rim, 3.0)) * near * mix(1.0, 0.35, inside);
    vec3 bg = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        vec2 o = off * (0.94 + 0.06 * float(i));
        bg += vec3(scene(uv + o * 0.90).r, scene(uv + o).g, scene(uv + o * 1.10).b);
    }
    bg /= 3.0;

    vec3 tint = vColor.rgb;
    vec3 refl = nyx_env(Sampler3, reflect(V, N));
    vec3 film = 0.5 + 0.5 * cos(6.2831853 * (rim * 1.5 + N.y * 0.45 + N.x * 0.2 + vec3(0.0, 0.33, 0.67)));
    vec3 paint = mix(tint, film, clamp(vUv.y, 0.0, 1.0));
    float fres = 0.03 + 0.97 * pow(rim, 3.6);

    vec3 col = bg * mix(vec3(1.0), tint, 0.10 + 0.22 * rim) + paint * 0.03;
    col = mix(col, refl * mix(vec3(1.0), paint * 1.35, 0.45), fres * 0.62);
    col += paint * pow(rim, 2.2) * 0.34;
    // jasny brzeg i dwa błyski jak na prawdziwym szkle
    col += mix(vec3(1.0), paint, 0.35) * smoothstep(0.62, 0.98, rim) * 0.38;
    vec3 R = reflect(V, N);
    col += vec3(1.0) * (pow(max(dot(R, normalize(vec3(0.45, 0.80, 0.30))), 0.0), 70.0) * 0.85
                      + pow(max(dot(R, normalize(vec3(-0.55, 0.35, -0.60))), 0.0), 40.0) * 0.28);
    // świecąca linia tam, gdzie szkło dotyka ziemi
    float h = abs(vUv.x);
    col += mix(vec3(1.0), paint, 0.6) * (exp(-h * h / 0.0010) * 0.55 + exp(-h / 0.10) * 0.22);

    fragColor = vec4(mix(raw, col, vColor.a * mix(1.0, 0.8, inside)), 1.0);
}
