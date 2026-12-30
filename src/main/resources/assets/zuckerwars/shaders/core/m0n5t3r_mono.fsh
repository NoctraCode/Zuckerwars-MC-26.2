#version 330

// update6 M0N5T3R monochrome (GUI-time pass over a copy of the finished world frame).
// Default: grayscale with vertex alpha = amount. PATCH: original colours inside a soft ellipse whose centre (rg) and
// half size (ba, x2) in texture space come in the vertex colour (restores mobs / entities to colour).
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 c = texture(Sampler0, texCoord0);
#ifdef PATCH
    vec2 hs = max(vertexColor.ba * 0.5, vec2(0.002));
    float d = length((texCoord0 - vertexColor.rg) / hs);
    float a = 1.0 - smoothstep(0.72, 1.0, d);
    if (a <= 0.0) {
        discard;
    }
    fragColor = vec4(c.rgb, a);
#else
    float l = dot(c.rgb, vec3(0.299, 0.587, 0.114));
    l = clamp((l - 0.5) * 1.12 + 0.5, 0.0, 1.0);
    vec3 g = vec3(l) * vec3(0.97, 1.0, 1.03);
    fragColor = vec4(g, vertexColor.a);
#endif
}
