package com.qwe123535.bamotionswap.render

/** GLSL ES 3.0 sources for the character shader, its outline pass and the shadow blob. */
object Shaders {

    private const val SKIN_COMMON = """
uniform mat4 uViewProj;
uniform mat4 uModel;
uniform highp sampler2D uBones;
uniform int uSkinned;
uniform int uBoneCount;

mat4 boneMatrix(int i) {
    int x = i * 4;
    vec4 c0 = texelFetch(uBones, ivec2(x + 0, 0), 0);
    vec4 c1 = texelFetch(uBones, ivec2(x + 1, 0), 0);
    vec4 c2 = texelFetch(uBones, ivec2(x + 2, 0), 0);
    vec4 c3 = texelFetch(uBones, ivec2(x + 3, 0), 0);
    return mat4(c0, c1, c2, c3);
}

vec3 toLinear(vec3 c) { return pow(c, vec3(2.2)); }
vec3 toSrgb(vec3 c) { return pow(c, vec3(1.0 / 2.2)); }
"""

    val CHARACTER_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aJoints;
layout(location = 4) in vec4 aWeights;
layout(location = 5) in vec3 aMorph;

$SKIN_COMMON

uniform float uMorphWeight;
uniform float uOutlineWidth;
uniform vec3 uOutlineDirScale;
uniform vec3 uCameraPos;
uniform vec3 uEyeDir;

out vec3 vNormal;
out vec3 vWorld;
out vec2 vUv;

void main() {
    vec3 pos = aPos + aMorph * uMorphWeight;
    vec3 nrm = aNormal;
    mat4 skin = mat4(1.0);
    if (uSkinned == 1) {
        skin = boneMatrix(int(aJoints.x)) * aWeights.x
             + boneMatrix(int(aJoints.y)) * aWeights.y
             + boneMatrix(int(aJoints.z)) * aWeights.z
             + boneMatrix(int(aJoints.w)) * aWeights.w;
    }
    vec4 world = uModel * skin * vec4(pos, 1.0);
    vec3 wn = normalize(mat3(uModel * skin) * nrm);
    if (uOutlineWidth > 0.0) {
        // MX-style: the outline thickens slightly with distance so it keeps a constant
        // on-screen weight instead of vanishing on far-away characters.
        float dist = length(uCameraPos - world.xyz);
        float scale = 1.0 + clamp(dist, 0.0, 6.0) * 0.35;
        world.xyz += normalize(mat3(uModel * skin) * nrm) * uOutlineWidth * uOutlineDirScale * scale;
    }
    vWorld = world.xyz;
    vNormal = wn;
    vUv = aUv;
    gl_Position = uViewProj * world;
}
"""

    val CHARACTER_FRAGMENT = """#version 300 es
precision highp float;

in vec3 vNormal;
in vec3 vWorld;
in vec2 vUv;

uniform sampler2D uBaseTex;
uniform int uHasTexture;
uniform vec4 uBaseColor;
uniform vec3 uLightDir;
uniform vec3 uCameraPos;
uniform vec3 uTint;
uniform float uAlphaTest;
uniform float uOpacity;
uniform int uToon;
uniform float uRimStrength;
uniform float uShadowThreshold;
uniform float uShadowSharpness;
uniform vec3 uOutlineColor;
uniform int uIsOutline;
uniform float uSpecular;

out vec4 fragColor;

vec3 toSrgb(vec3 c) { return pow(c, vec3(1.0 / 2.2)); }
vec3 toLinear(vec3 c) { return pow(c, vec3(2.2)); }

void main() {
    vec4 texel = uHasTexture == 1 ? texture(uBaseTex, vUv) : vec4(1.0);
    if (uAlphaTest > 0.0 && texel.a < uAlphaTest) discard;
    vec3 base = toLinear(texel.rgb) * uBaseColor.rgb;
    if (uIsOutline == 1) {
        // Coloured outline: a darkened tint of the material instead of flat black.
        vec3 oc = toLinear(texel.rgb) * uBaseColor.rgb * 0.32 + uOutlineColor * 0.25;
        fragColor = vec4(toSrgb(oc), 1.0);
        return;
    }
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCameraPos - vWorld);
    if (dot(N, V) < 0.0) N = -N;
    float ndl = dot(N, uLightDir);
    vec3 lit;
    if (uToon == 1) {
        float shadow = smoothstep(uShadowThreshold - uShadowSharpness, uShadowThreshold + uShadowSharpness, ndl);
        vec3 dark = base * 0.62;
        lit = mix(dark, base, shadow);
        // a soft second band for a slightly warmer highlight
        float high = smoothstep(0.82, 0.95, ndl);
        lit = mix(lit, base * 1.12, high * 0.6);
    } else {
        float wrap = clamp(ndl * 0.5 + 0.5, 0.0, 1.0);
        lit = base * (0.45 + 0.55 * wrap);
    }
    // hair / metal highlight band
    vec3 H = normalize(uLightDir + V);
    float spec = pow(max(dot(N, H), 0.0), 28.0) * uSpecular;
    lit += vec3(spec);
    float rim = pow(1.0 - clamp(dot(N, V), 0.0, 1.0), 2.5);
    lit += rim * uRimStrength * base;
    lit += vec3(0.06, 0.07, 0.10) * base; // ambient fill
    vec3 color = toSrgb(lit) * uTint;
    fragColor = vec4(color, uOpacity * texel.a);
}
"""

    val PANORAMA_VERTEX = """#version 300 es
precision highp float;
out vec2 vNdc;
void main() {
    vec2 p = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0);
    vNdc = p;
    gl_Position = vec4(p, 1.0, 1.0);
}
"""

    val PANORAMA_FRAGMENT = """#version 300 es
precision highp float;
in vec2 vNdc;
uniform mat4 uInvViewProj;
uniform vec3 uCamPos;
uniform sampler2D uPano;
out vec4 fragColor;
void main() {
    vec4 p = uInvViewProj * vec4(vNdc, 1.0, 1.0);
    vec3 dir = normalize(p.xyz / p.w - uCamPos);
    vec2 uv = vec2(atan(dir.z, dir.x) * 0.15915494 + 0.5, asin(clamp(dir.y, -1.0, 1.0)) * 0.31830989 + 0.5);
    fragColor = vec4(texture(uPano, uv).rgb, 1.0);
}
"""

    val SHADOW_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec2 aPos;
uniform mat4 uViewProj;
uniform vec3 uCenter;
uniform float uRadius;
out vec2 vUv;
void main() {
    vUv = aPos;
    vec3 p = uCenter + vec3(aPos.x * uRadius, 0.0, aPos.y * uRadius);
    gl_Position = uViewProj * vec4(p, 1.0);
}
"""

    val SHADOW_FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
uniform float uStrength;
out vec4 fragColor;
void main() {
    float d = length(vUv);
    float a = smoothstep(1.0, 0.15, d) * uStrength;
    fragColor = vec4(0.0, 0.0, 0.0, a);
}
"""
}
