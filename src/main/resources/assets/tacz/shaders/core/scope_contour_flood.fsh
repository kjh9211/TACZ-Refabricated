#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform ScopeContour {
    vec4 MaskRect;
    vec2 SourceSize;
    vec2 MapSize;
    vec2 TargetSize;
    vec2 PixelScale;
    int JumpStep;
    int OcularId;
};

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(floor(texCoord * TargetSize));
    if (any(greaterThanEqual(pixel, ivec2(MapSize)))) {
        fragColor = vec4(0.0);
        return;
    }
    vec4 best = vec4(0.0);
    float bestDistance = 1e30;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 neighbour = pixel + ivec2(x, y) * JumpStep;
            if (any(lessThan(neighbour, ivec2(0))) || any(greaterThanEqual(neighbour, ivec2(MapSize)))) continue;
            vec4 encoded = texelFetch(Sampler0, neighbour, 0);
            vec4 bytes = floor(encoded * 255.0 + 0.5);
            vec2 seed = vec2(bytes.r * 256.0 + bytes.g, bytes.b * 256.0 + bytes.a) - 1.0;
            if (seed.x < 0.0) continue;
            vec2 delta = (seed - vec2(pixel)) * PixelScale;
            float distanceSquared = dot(delta, delta);
            if (distanceSquared < bestDistance) {
                bestDistance = distanceSquared;
                best = encoded;
            }
        }
    }
    fragColor = best;
}
