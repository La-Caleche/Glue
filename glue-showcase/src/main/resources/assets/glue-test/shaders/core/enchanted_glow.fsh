#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

#ifndef ALPHA_CUTOUT
#define ALPHA_CUTOUT 0.1
#endif

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec4 lightMapColor;
layout(location = 4) in vec4 overlayColor;
layout(location = 5) in vec2 texCoord0;
layout(location = 6) in vec3 worldPos;

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    color *= vertexColor * ColorModulator;
    if (color.a < ALPHA_CUTOUT) discard;

    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;

    float t = worldPos.y * 3.0 + worldPos.x * 1.5;

    vec3 purple = vec3(0.6, 0.1, 0.9);
    vec3 gold   = vec3(1.0, 0.8, 0.2);
    float blend = sin(t * 2.0) * 0.5 + 0.5;
    vec3 enchantTint = mix(purple, gold, blend);

    float glowStrength = 0.4 + 0.2 * sin(t * 5.0);
    color.rgb = mix(color.rgb, color.rgb + enchantTint * 0.5, glowStrength);

    color.rgb = clamp(color.rgb * 1.3, 0.0, 1.0);

    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
