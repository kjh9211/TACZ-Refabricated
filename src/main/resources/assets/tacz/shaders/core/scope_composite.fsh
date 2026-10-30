#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform ScopeComposite {
    mat4 InvProjMat;
    // xy: eye-box centre in view space on the z = -90 plane, z: radius, w: 1 when the eye-box applies
    vec4 EyeBox;
    // 0: outside every ocular, 1: ocular outside eye-box, 2: ocular (inside eye-box when it applies),
    // 3: restore the pre-hand world image inside the ocular eye-box
    int Mode;
    int OcularId;
};

uniform sampler2D LayerSampler;
uniform sampler2D MaskSampler;
uniform sampler2D WorldSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

bool insideEyeBox(vec2 uv) {
    vec4 point = InvProjMat * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    if (abs(point.w) < 1e-6) {
        point = InvProjMat * vec4(uv * 2.0 - 1.0, 0.5, 1.0);
    }
    vec3 view = point.xyz / point.w;
    if (view.z >= 0.0) {
        return false;
    }
    // Same disc the old stencil inversion drew: view space, 90 units in front of the eye.
    vec2 onPlane = view.xy * (-90.0 / view.z);
    return length(onPlane - EyeBox.xy) <= EyeBox.z;
}

void main() {
    int ocular = int(texture(MaskSampler, texCoord).r * 255.0 + 0.5);
    bool keep;
    if (Mode == 0) {
        keep = ocular == 0;
    } else if (ocular != OcularId) {
        keep = false;
    } else if (Mode == 1) {
        keep = !insideEyeBox(texCoord);
    } else if (Mode == 2) {
        keep = EyeBox.w < 0.5 || insideEyeBox(texCoord);
    } else {
        keep = insideEyeBox(texCoord);
    }
    if (!keep) {
        discard;
    }
    // Layers hold premultiplied colour; the restored world is opaque.
    fragColor = Mode == 3 ? vec4(texture(WorldSampler, texCoord).rgb, 1.0) : texture(LayerSampler, texCoord);
}
