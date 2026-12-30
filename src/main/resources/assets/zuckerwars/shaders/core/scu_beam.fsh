#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

// Zuckerwars SCU Beacon beam: phasing white energy with black lines rising through it (the texture scrolls upward via the
// CPU-side UVs) and a chromatic-aberration pulse every 4 seconds (per-channel offset of the line pattern + red/cyan fringes).
// Only environmental fog dims it, so the beam stays visible at any distance.

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    float t = GameTime * 1200.0; // seconds
    float pulse = pow(max(0.0, sin(t * 1.5707963)), 24.0);
    float off = 0.01 + 0.08 * pulse;
    vec4 base = texture(Sampler0, texCoord0);
    float r = texture(Sampler0, texCoord0 + vec2(0.0, off)).r;
    float b = texture(Sampler0, texCoord0 - vec2(0.0, off)).b;
    float phase = 0.82 + 0.18 * sin(texCoord0.y * 3.0 - t * 4.0 + texCoord0.x * 6.2831853);
    vec3 col = vec3(r, base.g, b) * phase;
    float a = base.a;
    vec4 color = vec4(col, a) * vertexColor * ColorModulator;
    float fog = linear_fog_value(sphericalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd);
    fragColor = vec4(color.rgb * (1.0 - fog), color.a * (1.0 - fog));
}
