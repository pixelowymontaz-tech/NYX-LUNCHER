#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in vec3 Normal;

out vec3 vWorld;
out vec3 vNormal;
out vec2 vUv;
out vec4 vColor;
flat out vec3 vX;
flat out vec3 vZ;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vWorld = Position;
    vNormal = Normal;
    vUv = UV0;
    vColor = Color * ColorModulator;
    vX = ModelViewMat[0].xyz;
    vZ = ModelViewMat[2].xyz;
}
