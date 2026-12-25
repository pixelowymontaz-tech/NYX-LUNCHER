#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in vec3 Normal;

out vec3 vWorld;
out vec3 vNormal;
out vec3 vView;
out vec2 vUv;
out vec4 vColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vWorld = Position;
    vNormal = Normal;
    vView = mat3(ModelViewMat) * Normal;
    vUv = UV0;
    vColor = Color * ColorModulator;
}
