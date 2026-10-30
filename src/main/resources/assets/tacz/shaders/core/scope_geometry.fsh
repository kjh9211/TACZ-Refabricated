#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

// Silhouette of textured geometry: ocular stencil IDs (scope_stamp) or heat sources (scope_thermal_mask).
// The output value comes from ColorModulator; lighting and vertex colours are irrelevant to a mask.
void main() {
    if (texture(Sampler0, texCoord0).a < 0.1) {
        discard;
    }
    fragColor = ColorModulator;
}
