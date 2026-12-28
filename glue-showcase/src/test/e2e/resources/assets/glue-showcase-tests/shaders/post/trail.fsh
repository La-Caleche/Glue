#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D TrailSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

// Keeps the brightest a pixel has been since the trail was last cleared.
void main() {
    fragColor = vec4(max(texture(InSampler, texCoord).rgb, texture(TrailSampler, texCoord).rgb), 1.0);
}
