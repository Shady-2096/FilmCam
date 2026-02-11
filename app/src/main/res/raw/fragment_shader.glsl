#extension GL_OES_EGL_image_external : require
precision mediump float;

varying vec2 vTexCoord;

uniform samplerExternalOES uCameraTexture;
uniform sampler2D uLUTTexture;
uniform sampler2D uGrainTexture;

uniform float uGrainStrength;    // 0.0 - 1.0
uniform float uHighlightTone;   // -2.0 to 4.0 (mapped from int)
uniform float uShadowTone;      // -2.0 to 4.0
uniform float uSaturation;      // 0.0 - 2.0 (1.0 = neutral)
uniform float uSharpness;       // 0.0 - 2.0
uniform float uClarity;         // -1.0 to 1.0
uniform vec2 uWBShift;          // x=Red-Cyan, y=Blue-Yellow
uniform float uTime;            // for grain animation
uniform vec2 uResolution;       // screen resolution

// Hald CLUT LUT lookup: 64x64x64 packed in 512x512 (8x8 grid of 64x64 tiles)
vec3 lutLookup(vec3 color) {
    float lutSize = 64.0;
    float tileCount = 8.0;

    // Clamp input
    color = clamp(color, 0.0, 1.0);

    // Blue determines which tiles we sample
    float blueIndex = color.b * (lutSize - 1.0);
    float blueLow = floor(blueIndex);
    float blueHigh = min(ceil(blueIndex), lutSize - 1.0);
    float blueFrac = blueIndex - blueLow;

    // Tile position for low blue
    vec2 tileLow;
    tileLow.x = mod(blueLow, tileCount);
    tileLow.y = floor(blueLow / tileCount);

    // Tile position for high blue
    vec2 tileHigh;
    tileHigh.x = mod(blueHigh, tileCount);
    tileHigh.y = floor(blueHigh / tileCount);

    // UV within each tile
    vec2 innerUV;
    innerUV.x = (color.r * (lutSize - 1.0) + 0.5) / (lutSize * tileCount);
    innerUV.y = (color.g * (lutSize - 1.0) + 0.5) / (lutSize * tileCount);

    // Sample from both tiles
    vec2 uvLow = tileLow / tileCount + innerUV;
    vec2 uvHigh = tileHigh / tileCount + innerUV;

    vec3 colorLow = texture2D(uLUTTexture, uvLow).rgb;
    vec3 colorHigh = texture2D(uLUTTexture, uvHigh).rgb;

    // Interpolate between blue layers
    return mix(colorLow, colorHigh, blueFrac);
}

// Simple tone curve adjustment
vec3 applyToneCurve(vec3 color, float highlights, float shadows) {
    // Highlights affect the upper range
    float highlightStrength = highlights * 0.1;
    // Shadows affect the lower range
    float shadowStrength = shadows * 0.1;

    vec3 result;
    for (int i = 0; i < 3; i++) {
        float c = color[i];
        // Apply shadow adjustment (affects darks more)
        c = c + shadowStrength * (1.0 - c) * (1.0 - c);
        // Apply highlight adjustment (affects brights more)
        c = c + highlightStrength * c * c;
        result[i] = clamp(c, 0.0, 1.0);
    }
    return result;
}

// Saturation adjustment in luminance space
vec3 applySaturation(vec3 color, float saturation) {
    float luminance = dot(color, vec3(0.2126, 0.7152, 0.0722));
    return mix(vec3(luminance), color, saturation);
}

// White balance shift
vec3 applyWBShift(vec3 color, vec2 shift) {
    // shift.x: positive = warmer (more red), negative = cooler (more cyan)
    // shift.y: positive = more yellow, negative = more blue
    float shiftScale = 0.02;
    color.r += shift.x * shiftScale;
    color.b -= shift.x * shiftScale;
    color.r += shift.y * shiftScale * 0.5;
    color.g += shift.y * shiftScale * 0.5;
    color.b -= shift.y * shiftScale;
    return clamp(color, 0.0, 1.0);
}

// Film grain using noise
float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    // Sample camera
    vec3 color = texture2D(uCameraTexture, vTexCoord).rgb;

    // Apply white balance shift
    color = applyWBShift(color, uWBShift);

    // Apply LUT (film simulation)
    color = lutLookup(color);

    // Apply tone curve
    color = applyToneCurve(color, uHighlightTone, uShadowTone);

    // Apply saturation
    color = applySaturation(color, uSaturation);

    // Apply clarity (simple local contrast boost via unsharp mask approximation)
    if (abs(uClarity) > 0.01) {
        float lum = dot(color, vec3(0.2126, 0.7152, 0.0722));
        float midtone = smoothstep(0.0, 0.5, lum) * smoothstep(1.0, 0.5, lum);
        color = color + uClarity * 0.2 * midtone * (color - vec3(lum));
        color = clamp(color, 0.0, 1.0);
    }

    // Apply grain
    if (uGrainStrength > 0.0) {
        vec2 grainUV = gl_FragCoord.xy / uResolution;
        float grain = hash(grainUV * 1000.0 + uTime) - 0.5;
        color += grain * uGrainStrength * 0.15;
        color = clamp(color, 0.0, 1.0);
    }

    gl_FragColor = vec4(color, 1.0);
}
