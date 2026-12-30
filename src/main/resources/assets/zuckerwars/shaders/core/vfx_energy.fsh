#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

// Zuckerwars GPU boss VFX: additive energy strips. Vertex alpha carries the cross-section falloff (0 at the edges, 1 on the core),
// so the same geometry also looks right through the vanilla lightning fallback. Only environmental fog (water, lava, blindness,
// powder snow) dims it; render-distance fog is ignored so the effects stay readable at long range.

uniform sampler2D Sampler0; // textures/vfx/*.png: what Iris's spidereyes program samples; unused by this shader

in float sphericalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec4 color = vertexColor * ColorModulator;
    if (color.a < -1.0) color *= texture(Sampler0, texCoord0); // never true; keeps Sampler0 bound
    float t = GameTime * 24000.0;
#ifdef PORTAL
    vec2 c = (texCoord0 - 0.5) * vec2(0.625, 1.0);
    float r = length(c);
    float ang = atan(c.y, c.x);
    float swirl = 0.5 + 0.5 * sin(ang * 3.0 + r * 18.0 - t * 0.15);
    float rim = smoothstep(0.30, 0.48, max(abs(texCoord0.x - 0.5) * 1.0, abs(texCoord0.y - 0.5)));
    float intensity = 0.45 + 0.55 * swirl;
    color.rgb = color.rgb * intensity + vec3(1.0) * (pow(swirl, 8.0) * 0.35 + rim * 0.25);
    color.a *= 0.55 + 0.45 * intensity;
#else
    float flicker = 0.88 + 0.12 * sin(texCoord0.x * 37.0 - t * 0.9);
    float core = smoothstep(0.72, 1.0, color.a);
    color.rgb = mix(color.rgb, vec3(1.0), core * 0.55) * flicker;
#endif
    float fog = linear_fog_value(sphericalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd);
    fragColor = vec4(color.rgb * (1.0 - fog), color.a * (1.0 - fog));
}
