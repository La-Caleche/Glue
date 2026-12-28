#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(std140) uniform TintConfig {
    vec4 Added;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

// Adds a colour: drawn twice, it adds it twice.
void main() {
    fragColor = vec4(texture(InSampler, texCoord).rgb + Added.rgb, 1.0);
}
