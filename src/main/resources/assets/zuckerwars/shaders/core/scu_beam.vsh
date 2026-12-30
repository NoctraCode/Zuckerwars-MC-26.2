#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// Zuckerwars SCU Beacon beam (BLOCK vertex format: Position, Color, UV0, UV2; UV2 is unused here).
in vec3 Position;
in vec4 Color;
in vec2 UV0;

out float sphericalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    sphericalVertexDistance = fog_spherical_distance(Position);
    vertexColor = Color;
    texCoord0 = UV0;
}
