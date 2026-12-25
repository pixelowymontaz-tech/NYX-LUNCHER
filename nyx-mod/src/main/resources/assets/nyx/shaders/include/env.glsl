// Panorama nieba wokół gracza (składana w kodzie z nieba Nyx albo kolorów nieba gry).
vec3 nyx_env(sampler2D env, vec3 d) {
    float u = atan(d.z, d.x) * 0.15915494;
    float v = clamp(0.5 - asin(clamp(d.y, -1.0, 1.0)) * 0.31830989, 0.002, 0.998);
    // bez mipmap: textureLod nie robi szwu tam, gdzie u przeskakuje z 1 na 0
    return textureLod(env, vec2(u, v), 0.0).rgb;
}
