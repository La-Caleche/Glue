#version 150

// One step down the bloom chain: a 13-tap filter of the level above, read at its texel size, which keeps thin
// bright shapes from shimmering as they move across texels.

uniform sampler2D Source;
uniform vec2 SrcTexel;

in vec2 texCoord;
out vec4 fragColor;

vec3 tap(float x, float y) {
    return texture(Source, texCoord + SrcTexel * vec2(x, y)).rgb;
}

void main() {
    vec3 corners = tap(-2.0, 2.0) + tap(2.0, 2.0) + tap(-2.0, -2.0) + tap(2.0, -2.0);
    vec3 edges = tap(0.0, 2.0) + tap(-2.0, 0.0) + tap(2.0, 0.0) + tap(0.0, -2.0);
    vec3 inner = tap(-1.0, 1.0) + tap(1.0, 1.0) + tap(-1.0, -1.0) + tap(1.0, -1.0);
    vec3 color = tap(0.0, 0.0) * 0.125 + corners * 0.03125 + edges * 0.0625 + inner * 0.125;
    fragColor = vec4(max(color, vec3(0.0)), 1.0);
}
