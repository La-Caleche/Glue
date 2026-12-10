#version 150

uniform sampler2D CaptureColor;
uniform sampler2D CaptureDepth;
uniform sampler2D SceneDepth;
uniform int HasSceneDepth;
// CaptureClass.discardRule(): 1 drops near-black texels, 2 those nothing was drawn on.
uniform int DiscardRule;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 color = texture(CaptureColor, texCoord);

    if (DiscardRule == 1) {
        float luminance = dot(color.rgb, vec3(0.299, 0.587, 0.114));
        if (luminance < 0.004) discard;
    } else if (DiscardRule == 2 && color.a < 0.005) {
        discard;
    }

    if (HasSceneDepth == 1) {
        float capturedZ = texture(CaptureDepth, texCoord).r;
        float sceneZ = texture(SceneDepth, texCoord).r;
        if (capturedZ >= sceneZ) discard;
    }

    fragColor = color;
}
