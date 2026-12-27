#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D SceneColor;
uniform sampler2D SceneDepth;

layout(location = 0) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

// The left half inverts the image behind it. The right half is green over something, and red over the empty sky.
void main() {
    ivec2 here = ivec2(gl_FragCoord.xy);
    if (texCoord0.x < 0.5) fragColor = vec4(1.0 - texelFetch(SceneColor, here, 0).rgb, 1.0);
    else fragColor = texelFetch(SceneDepth, here, 0).r > 0.0 ? vec4(0.0, 1.0, 0.0, 1.0) : vec4(1.0, 0.0, 0.0, 1.0);
}
