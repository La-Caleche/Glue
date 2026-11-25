#version 150

// One step up the bloom chain: a 3x3 tent filter of the level below, read at its texel size and scaled by Scale. The
// blend adds it onto the level above, or onto the image at the last step.

uniform sampler2D Source;
uniform vec2 SrcTexel;
uniform float Scale;

in vec2 texCoord;
out vec4 fragColor;

vec3 tap(float x, float y) {
    return texture(Source, texCoord + SrcTexel * vec2(x, y)).rgb;
}

void main() {
    vec3 corners = tap(-1.0, 1.0) + tap(1.0, 1.0) + tap(-1.0, -1.0) + tap(1.0, -1.0);
    vec3 edges = tap(0.0, 1.0) + tap(-1.0, 0.0) + tap(1.0, 0.0) + tap(0.0, -1.0);
    vec3 color = (tap(0.0, 0.0) * 4.0 + edges * 2.0 + corners) / 16.0;
    fragColor = vec4(color * Scale, 0.0);
}
