#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform ScopeContour {
    // Screen pixel rectangle covered by the map: xy origin, zw size
    vec4 MaskRect;
    vec2 SourceSize;
    vec2 MapSize;
    vec2 TargetSize;
    vec2 PixelScale;
    int JumpStep;
    int OcularId;
};

uniform sampler2D MaskSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 pixel = floor(texCoord * TargetSize);
    if (any(greaterThanEqual(pixel, MapSize))) {
        fragColor = vec4(0.0);
        return;
    }
    vec2 source = MaskRect.xy + (pixel + 0.5) / MapSize * MaskRect.zw;
    int ocular = int(texture(MaskSampler, source / SourceSize).r * 255.0 + 0.5);
    // Exterior texels seed the distance transform. Zero encodes an unassigned interior texel.
    vec2 coordinate = pixel + 1.0;
    vec2 high = floor(coordinate / 256.0);
    vec2 low = mod(coordinate, 256.0);
    fragColor = ocular != OcularId ? vec4(high.x, low.x, high.y, low.y) / 255.0 : vec4(0.0);
}
