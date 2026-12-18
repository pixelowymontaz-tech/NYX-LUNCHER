#version 330

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform MotionConfig {
    mat4 InvViewProj;
    mat4 PrevViewProj;
    vec4 Params; // x: długość smugi, y: liczba próbek, z: maks. długość
};

in vec2 texCoord;

out vec4 fragColor;

// Nyx motion blur: prawdziwe rozmycie ruchu kamery.
// Z głębi odtwarzamy punkt w świecie, liczymy gdzie był na ekranie w poprzedniej klatce
// i uśredniamy obraz wzdłuż tej drogi.
void main() {
    float depth = min(texture(DepthSampler, texCoord).r, 0.99999);
    vec4 ndc = vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 world = InvViewProj * ndc;
    world /= world.w;
    vec4 prev = PrevViewProj * vec4(world.xyz, 1.0);
    vec2 prevUv = (prev.xy / prev.w) * 0.5 + 0.5;
    vec2 vel = (texCoord - prevUv) * Params.x;
    if (prev.w <= 0.0) vel = vec2(0.0);
    float len = length(vel);
    if (len > Params.z) vel *= Params.z / len;

    // smuga krótsza niż pół piksela – bez rozmycia (1 odczyt zamiast 6–16)
    vec2 px = vel * vec2(textureSize(InSampler, 0));
    float pxLen = length(px);
    if (pxLen < 0.5) {
        fragColor = vec4(texture(InSampler, texCoord).rgb, 1.0);
        return;
    }
    // jedna próbka na 2 piksele smugi (filtr dwuliniowy wypełnia środek), najwyżej ustawiona jakość
    int n = int(clamp(ceil(pxLen * 0.5) + 1.0, 3.0, Params.y));
    vec3 acc = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < n; i++) {
        float t = float(i) / float(n - 1) - 0.5;
        // środek smugi waży więcej – miękkie, filmowe rozmycie
        float w = 1.0 - abs(t) * 0.8;
        acc += texture(InSampler, clamp(texCoord + vel * t, vec2(0.001), vec2(0.999))).rgb * w;
        total += w;
    }
    fragColor = vec4(acc / total, 1.0);
}
