#version 150

out vec2 texCoord;

// One triangle over the whole screen, its corners taken from the vertex index rather than a buffer:
// (0, 0), (2, 0) and (0, 2) in texture space, clipped to the viewport.
void main() {
    texCoord = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    gl_Position = vec4(texCoord * 2.0 - 1.0, 0.0, 1.0);
}
